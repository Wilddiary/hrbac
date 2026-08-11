# 09 — Advanced topics

This document covers patterns for adopters who need more than the
default engine provides.

## Custom AuthorizationEngine

The `AuthorizationEngine` interface is small. You can implement your own
from scratch, or — more commonly — wrap `DefaultAuthorizationEngine`
to add behavior.

### Wrapping the default engine

```java
public final class LoggingAuthorizationEngine implements AuthorizationEngine {

  private final AuthorizationEngine delegate;
  private final Logger log = LoggerFactory.getLogger(getClass());

  public LoggingAuthorizationEngine(AuthorizationEngine delegate) {
    this.delegate = delegate;
  }

  @Override
  public boolean has(Principal p, String permission) {
    boolean ok = delegate.has(p, permission);
    log.info("has principal={} perm={} -> {}", p.getId(), permission, ok);
    return ok;
  }

  @Override
  public void require(Principal p, String permission) {
    delegate.require(p, permission);
  }

  @Override
  public boolean hasInScope(Principal p, String permission, Object scopeId) {
    return delegate.hasInScope(p, permission, scopeId);
  }

  @Override
  public void requireInScope(Principal p, String permission, Object scopeId) {
    delegate.requireInScope(p, permission, scopeId);
  }
}
```

Register it as a bean to override the auto-configured engine:

```java
@Bean
AuthorizationEngine engine(AuthorizationEngine defaultEngine) {
  return new LoggingAuthorizationEngine(defaultEngine);
}
```

> **Note:** the Spring Boot starter registers `DefaultAuthorizationEngine`
> as a bean. If you want to wrap it, inject it and return your wrapper.
> Use `@Primary` on your wrapper bean if needed.

## Scope-aware engine decorator

The default `DefaultAuthorizationEngine` caches the **union of all
scopes** per principal. On a cache hit, `hasInScope` does not re-filter
by scope. This is a deliberate trade-off: it makes the cache simple and
fast, and most adopters either (a) do not use scopes, (b) do not cache,
or (c) encode scope in permission codes.

If you need **strict scope isolation with caching**, wrap the engine
and call the scoped resolver on every check (bypassing the cache for
scoped checks), or encode scope into permission codes.

### Option A — encode scope in permission codes

Make every permission code scope-qualified at grant time:
`tenant-123:document:write`. Then `has(principal, "tenant-123:document:write")`
is already scope-correct, and the cache works perfectly because the
union of all scope-qualified codes is exactly what you want to cache.

This is the simplest and fastest approach. The cost is that your
permission strings get longer and you need a convention for building
them at grant time and at check time.

### Option B — bypass the cache for scoped checks

```java
public final class ScopeStrictAuthorizationEngine implements AuthorizationEngine {

  private final PermissionResolver resolver;
  private final HrbacMetrics metrics;
  private final AuthorizationAuditSink audit;

  public ScopeStrictAuthorizationEngine(PermissionResolver resolver,
                                        HrbacMetrics metrics,
                                        AuthorizationAuditSink audit) {
    this.resolver = resolver;
    this.metrics = metrics;
    this.audit = audit;
  }

  @Override
  public boolean has(Principal p, String permission) {
    return hasInScope(p, permission, null);
  }

  @Override
  public void require(Principal p, String permission) {
    requireInScope(p, permission, null);
  }

  @Override
  public boolean hasInScope(Principal p, String permission, Object scopeId) {
    long start = System.nanoTime();
    Set<String> effective = resolver.effectivePermissionsInScope(p, scopeId);
    metrics.recordResolution(System.nanoTime() - start);
    boolean granted = effective.contains(permission);
    audit.record(new AuthorizationDecision(p.getId(), permission,
                                            Optional.ofNullable(scopeId), granted));
    return granted;
  }

  @Override
  public void requireInScope(Principal p, String permission, Object scopeId) {
    if (!hasInScope(p, permission, scopeId)) {
      throw new PermissionDeniedException(permission, scopeId);
    }
  }
}
```

This bypasses the cache entirely for scoped checks. The resolver runs
on every check, which is fine if your resolver is fast (e.g., a single
recursive CTE on an indexed principal id).

## Wildcards in permissions

The default resolver does exact string matching. If you want
`document:*` to imply `document:read`, implement it in your resolver:

```java
@Override
public Set<String> effectivePermissions(Principal principal) {
  Set<String> raw = jdbc.queryForList(SQL, String.class, principal.getId());
  Set<String> expanded = new HashSet<>();
  for (String perm : raw) {
    expanded.add(perm);
    if (perm.endsWith(":*")) {
      String prefix = perm.substring(0, perm.length() - 1);
      // Add all known permissions starting with this prefix.
      // Requires a permission catalog; cache it for performance.
      for (String known : permissionCatalog.findByPrefix(prefix)) {
        expanded.add(known);
      }
    }
  }
  return expanded;
}
```

Cache the permission catalog in memory so you do not query the database
on every check.

## Permission hierarchies (action inheritance)

A common request is "if you have `document:write`, you also have
`document:read`". The library does not do this automatically — it would
require a permission definition catalog and a hierarchy model. You can
implement it in your resolver:

```java
private static final Map<String, Set<String>> IMPLIED = Map.of(
    "document:write", Set.of("document:read"),
    "document:delete", Set.of("document:write", "document:read"),
    "document:admin", Set.of("document:delete", "document:write", "document:read"));

@Override
public Set<String> effectivePermissions(Principal principal) {
  Set<String> direct = /* ... resolve direct ... */;
  Set<String> expanded = new HashSet<>(direct);
  for (String perm : direct) {
    expanded.addAll(IMPLIED.getOrDefault(perm, Set.of()));
  }
  return expanded;
}
```

This is a policy decision; keep it in your resolver, not in the engine.

## Performance tuning

### Cache sizing

The in-memory cache is unbounded by default. For high-cardinality
principal populations, wrap it with a size-bounded cache (e.g., Caffeine):

```java
public final class CaffeineEffectivePermissionCache implements EffectivePermissionCache {

  private final Cache<Object, Set<String>> cache;

  public CaffeineEffectivePermissionCache() {
    this.cache = Caffeine.newBuilder()
        .maximumSize(10_000)
        .expireAfterWrite(Duration.ofMinutes(10))
        .build();
  }

  @Override
  public Optional<Set<String>> get(Object principalId) {
    return Optional.ofNullable(cache.getIfPresent(principalId));
  }

  @Override
  public void put(Object principalId, Set<String> permissions, Duration ttl) {
    cache.put(principalId, permissions);
  }

  @Override
  public void invalidate(Object principalId) {
    cache.invalidate(principalId);
  }
}
```

### Resolver query performance

The recursive CTE in `HrbacRoleRepository` is the hot path. Ensure
these indexes exist (they are created by `V1__hrbac_schema.sql`):

- `hrbac_principal_role (principal_id)` — primary key covers this
- `hrbac_role_parent (child_id)` — primary key covers this
- `hrbac_role_permission (role_id)` — primary key covers this

For large role graphs, consider materializing the transitive closure
of `hrbac_role_parent` into a separate table, refreshed on mutation.
This trades mutation cost for query speed.

### Avoiding N+1 in admin UIs

When listing all principals and their effective permissions, do not
call `engine.has(...)` per principal per permission. Instead, call
`resolver.effectivePermissions(principal)` once per principal and
check membership in memory.

## Custom PermissionResolver without JPA

If you store roles and permissions in a non-relational store (e.g.,
Neo4j, DynamoDB, a config file), implement `PermissionResolver` directly.
The engine does not care where the permissions come from.

```java
public final class Neo4jPermissionResolver implements PermissionResolver {

  private final Neo4jClient client;

  public Neo4jPermissionResolver(Neo4jClient client) {
    this.client = client;
  }

  @Override
  public Set<String> effectivePermissions(Principal principal) {
    String cypher = """
        MATCH (u:User {id: $principalId})-[:HAS_ROLE]->(r:Role)
        OPTIONAL MATCH (r)-[:EXTENDS*0..]->(parent:Role)
        OPTIONAL MATCH (parent)-[:GRANTS]->(p:Permission)
        RETURN DISTINCT p.code AS code
        """;
    Collection<String> codes = client.query(cypher)
        .bind(principal.getId()).to("principalId")
        .fetchAs(String.class)
        .mappedBy((type, record) -> record.get("code").asString())
        .all();
    return Set.copyOf(codes);
  }

  @Override
  public Set<String> effectivePermissionsInScope(Principal p, Object scopeId) {
    return effectivePermissions(p);
  }
}
```

## Testing

### Unit tests with the engine

Use an in-memory resolver and the single-arg engine constructor:

```java
class MyServiceTest {

  private MyService service;
  private InMemoryPermissionResolver resolver;

  @BeforeEach
  void setup() {
    resolver = new InMemoryPermissionResolver();
    var engine = new DefaultAuthorizationEngine(resolver);
    service = new MyService(engine);
  }

  @Test
  void allowsWriteWhenPermissionGranted() {
    resolver.grant("alice", "document:write");
    assertThat(service.canWrite(() -> "alice")).isTrue();
  }

  @Test
  void deniesWriteWhenPermissionMissing() {
    assertThat(service.canWrite(() -> "bob")).isFalse();
  }
}
```

### Integration tests with Testcontainers

For the JPA adapter, use Testcontainers PostgreSQL:

```java
@Testcontainers
@SpringBootTest
class JpaPermissionResolverIntegrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15");

  @DynamicPropertySource
  static void postgresProps(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
  }

  @Autowired AuthorizationEngine engine;

  @Test
  void resolvesInheritedPermissions() {
    // ... seed roles, parents, assignments via repositories ...
    assertThat(engine.has(() -> aliceId, "document:read")).isTrue();
  }
}
```

See `JpaPermissionResolverIntegrationTest` in the source tree for a
complete example.

### Testing custom resolvers

Test your resolver independently of the engine. The contract is simple:
given a principal, return the correct set of permission codes. Test
the recursive cases (grandparent inheritance, diamond inheritance,
cycles if your schema allows them) explicitly.
