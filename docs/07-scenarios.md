# 07 — Adoption scenarios

This document walks through ten common adoption scenarios with
copy-pasteable code. Each scenario is self-contained; pick the one
closest to your situation and adapt.

## Scenario index

1. [Plain Java, in-memory resolver, no framework](#1-plain-java-in-memory-resolver)
2. [Spring Boot with JPA and PostgreSQL](#2-spring-boot-with-jpa-and-postgresql)
3. [Hierarchical roles with inheritance](#3-hierarchical-roles-with-inheritance)
4. [Multi-tenant authorization with scopes](#4-multi-tenant-authorization-with-scopes)
5. [Existing schema — custom PermissionResolver](#5-existing-schema-custom-permissionresolver)
6. [Multi-node deployment with Redis cache](#6-multi-node-deployment-with-redis-cache)
7. [Resource-level authorization](#7-resource-level-authorization)
8. [Auditing every decision](#8-auditing-every-decision)
9. [Micrometer metrics in Spring Boot](#9-micrometer-metrics-in-spring-boot)
10. [Migrating from flat RBAC to HRBAC](#10-migrating-from-flat-rbac-to-hrbac)

---

## 1. Plain Java, in-memory resolver

You have a small application (CLI, desktop, single-process service) and
just want hierarchical role checks without a database.

```java
import com.wilddiary.hrbac.*;
import java.util.*;

public final class InMemoryHrbacExample {

  public static void main(String[] args) {
    Map<String, Set<String>> store = new HashMap<>();
    PermissionResolver resolver = new PermissionResolver() {
      @Override public Set<String> effectivePermissions(Principal p) {
        return Set.copyOf(store.getOrDefault(p.getId(), Set.of()));
      }
      @Override public Set<String> effectivePermissionsInScope(Principal p, Object s) {
        return effectivePermissions(p);
      }
    };

    AuthorizationEngine engine = new DefaultAuthorizationEngine(resolver);

    store.put("alice", Set.of("document:read", "document:write"));
    store.put("bob",   Set.of("document:read"));

    System.out.println(engine.has(() -> "alice", "document:write")); // true
    System.out.println(engine.has(() -> "bob",   "document:write")); // false

    try {
      engine.require(() -> "bob", "document:write");
    } catch (PermissionDeniedException e) {
      System.out.println("denied: " + e.permission());
    }
  }
}
```

This is the simplest possible adoption. The resolver is the only thing
you implement; the engine is one line.

---

## 2. Spring Boot with JPA and PostgreSQL

You have a Spring Boot app and want HRBAC backed by a PostgreSQL
database.

### Dependencies

```xml
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-jpa</artifactId>
</dependency>
```

### Configuration

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/myapp
    username: myapp
    password: secret
  flyway:
    enabled: true             # runs V1__hrbac_schema.sql from the jar
  jpa:
    hibernate:
      ddl-auto: validate       # do not let Hibernate modify the schema

hrbac:
  cache:
    type: memory
    ttl: 10m
  metrics-enabled: true
```

### Use the engine in a controller

```java
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

  private final AuthorizationEngine authz;

  public DocumentController(AuthorizationEngine authz) {
    this.authz = authz;
  }

  @PostMapping("/{id}")
  public ResponseEntity<Void> update(@PathVariable String id,
                                    @RequestHeader("X-User-Id") UUID userId) {
    authz.require(() -> userId, "document:write");
    // ... business logic
    return ResponseEntity.noContent().build();
  }
}
```

The Spring Boot starter wires the `AuthorizationEngine`,
`JpaPermissionResolver`, in-memory cache, and Micrometer metrics
automatically. You only inject the engine.

### Seeding roles

See scenario 3 for a worked example of building a role hierarchy with
the JPA entities.

---

## 3. Hierarchical roles with inheritance

This scenario focuses on the inheritance graph itself. Suppose you want
this hierarchy:

```
VIEWER  -> EDITOR -> MANAGER -> ADMIN
  read     write    delete      admin
```

```java
@Transactional
public void buildHierarchy() {
  JpaPermission read   = perms.save(new JpaPermission("doc:read",   "Read",   "doc", "LIST", 0));
  JpaPermission write  = perms.save(new JpaPermission("doc:write",  "Write",  "doc", "LIST", 1));
  JpaPermission delete = perms.save(new JpaPermission("doc:delete", "Delete", "doc", "LIST", 2));
  JpaPermission admin  = perms.save(new JpaPermission("doc:admin",   "Admin",   "doc", "LIST", 3));

  JpaRole viewer  = roles.save(JpaRole.createSystem(newId(), null, "VIEWER",  "Viewer"));
  JpaRole editor = roles.save(JpaRole.createSystem(newId(), null, "EDITOR",  "Editor"));
  JpaRole manager = roles.save(JpaRole.createSystem(newId(), null, "MANAGER", "Manager"));
  JpaRole adminRole = roles.save(JpaRole.createSystem(newId(), null, "ADMIN",  "Admin"));

  rolePerms.save(new JpaRolePermission(viewer.getId(),  "doc:read"));
  rolePerms.save(new JpaRolePermission(editor.getId(), "doc:write"));
  rolePerms.save(new JpaRolePermission(manager.getId(), "doc:delete"));
  rolePerms.save(new JpaRolePermission(adminRole.getId(), "doc:admin"));

  // Inheritance: EDITOR -> VIEWER, MANAGER -> EDITOR, ADMIN -> MANAGER
  parents.save(new JpaRoleParent(editor.getId(),  viewer.getId()));
  parents.save(new JpaRoleParent(manager.getId(), editor.getId()));
  parents.save(new JpaRoleParent(adminRole.getId(), manager.getId()));

  // Assign MANAGER to alice
  assignments.save(new JpaPrincipalRole(aliceId, manager.getId()));
}
```

Now `engine.has(() -> aliceId, "doc:read")` returns `true` because:

1. alice has `MANAGER`.
2. `MANAGER` inherits from `EDITOR` (which grants `doc:write`).
3. `EDITOR` inherits from `VIEWER` (which grants `doc:read`).
4. The recursive CTE walks the chain and unions all permissions.

You only grant each permission **once**, at the most specific role.
Reorganization (e.g., adding a new role between `EDITOR` and `MANAGER`)
is a single `hrbac_role_parent` insert — no permission re-grants.

---

## 4. Multi-tenant authorization with scopes

You run a SaaS app where each tenant has its own users and roles, plus
some platform-wide staff who can access any tenant.

### Schema setup

Use the same neutral schema. `scope_id` is the tenant id.

```java
@Transactional
public void seedTenantRoles(UUID tenantId) {
  // Tenant-scoped EDITOR role
  JpaRole tenantEditor = roles.save(
      JpaRole.createSystem(newId(), tenantId, "EDITOR", "Tenant Editor"));
  rolePerms.save(new JpaRolePermission(tenantEditor.getId(), "doc:write"));

  // Global SUPPORT role (scope_id = null)
  JpaRole support = roles.save(
      JpaRole.createSystem(newId(), null, "SUPPORT", "Support Engineer"));
  rolePerms.save(new JpaRolePermission(support.getId(), "doc:read"));
}

@Transactional
public void assignInTenant(UUID principalId, UUID tenantId) {
  JpaRole tenantEditor = roles.findByCodeAndScopeId("EDITOR", tenantId)
      .orElseThrow();
  assignments.save(new JpaPrincipalRole(principalId, tenantEditor.getId()));
  cache.invalidate(principalId);
}
```

### Check in scope

```java
// Does alice have doc:write in tenant t-123?
boolean ok = engine.hasInScope(() -> aliceId, "doc:write", tenantId);

// Throw if not
engine.requireInScope(() -> aliceId, "doc:write", tenantId);
```

The scoped resolver returns:

- Permissions from global roles (`scope_id IS NULL`) — applies in every
  tenant.
- Permissions from roles scoped to `tenantId`.

A support engineer with the global `SUPPORT` role can read documents in
**any** tenant. A tenant user with the tenant-scoped `EDITOR` role can
only write in their own tenant.

### Strict scope isolation with caching

> The default `DefaultAuthorizationEngine` caches the **union of all
> scopes** per principal. When you call `hasInScope` on a cache hit,
> the engine does **not** re-filter by scope. This is fine if your
> permission codes are already scope-qualified or if you do not cache.
> For strict scope isolation with caching, see
> [09 — Advanced topics → Scope-aware engine decorator](09-advanced-topics.md#scope-aware-engine-decorator).

---

## 5. Existing schema — custom PermissionResolver

You already have a `users`, `roles`, `user_roles`, and
`role_permissions` table from a previous RBAC system. You want to use
the HRBAC engine without migrating data.

### Skip the JPA adapter, implement your own resolver

```java
@Component
public class LegacySchemaPermissionResolver implements PermissionResolver {

  private final JdbcTemplate jdbc;

  public LegacySchemaPermissionResolver(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Set<String> effectivePermissions(Principal principal) {
    Long userId = (Long) principal.getId();

    String sql = """
        WITH RECURSIVE inherited AS (
            SELECT r.id AS role_id
            FROM user_roles ur JOIN roles r ON r.id = ur.role_id
            WHERE ur.user_id = ?
            UNION
            SELECT rp.parent_role_id
            FROM role_parents rp JOIN inherited i ON rp.role_id = i.role_id
        )
        SELECT DISTINCT p.code
        FROM inherited i
        JOIN role_permissions rp ON rp.role_id = i.role_id
        JOIN permissions p ON p.id = rp.permission_id
        """;

    return new HashSet<>(jdbc.queryForList(sql, String.class, userId));
  }

  @Override
  public Set<String> effectivePermissionsInScope(Principal p, Object scopeId) {
    // If your legacy schema has no scope concept, return the same set.
    return effectivePermissions(p);
  }
}
```

### Wire it up

Add `hrbac-spring-boot-starter` (but **not** `hrbac-jpa`). The starter
will see your `PermissionResolver` bean and wire the engine around it.

```xml
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-core</artifactId>
</dependency>
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
```

```yaml
hrbac:
  cache:
    type: memory
    ttl: 5m
```

The engine is now ready. Your existing data is untouched.

---

## 6. Multi-node deployment with Redis cache

You run multiple instances of your Spring Boot app behind a load
balancer. Each instance must see the same cached permissions.

### Dependencies

```xml
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-jpa</artifactId>
</dependency>
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-redis</artifactId>
</dependency>
```

### Configuration

```yaml
spring:
  data:
    redis:
      host: redis.internal
      port: 6379

hrbac:
  cache:
    type: redis
    ttl: 5m
```

### Invalidation across nodes

When one instance mutates permissions, other instances' caches must be
invalidated. The simplest approach is a short TTL plus explicit
invalidation on the mutating instance; other instances pick up the
change within the TTL window.

For immediate consistency, add a Redis pub/sub invalidation fan-out.
The library does not ship this, but it is straightforward:

```java
@Component
public class CacheInvalidationListener {

  private final EffectivePermissionCache cache;
  private final StringRedisTemplate redis;

  public CacheInvalidationListener(EffectivePermissionCache cache,
                                    StringRedisTemplate redis) {
    this.cache = cache;
    this.redis = redis;
  }

  @PostConstruct
  void subscribe() {
    MessageListener listener = (message, pattern) -> {
      String principalId = new String(message.getBody());
      cache.invalidate(principalId);
    };
    var container = new RedisMessageListenerContainer();
    container.setConnectionFactory(redis.getConnectionFactory());
    container.addMessageListener(listener, new ChannelTopic("hrbac:invalidate"));
    container.start();
  }

  public void publishInvalidation(String principalId) {
    redis.convertAndSend("hrbac:invalidate", principalId);
  }
}
```

Call `publishInvalidation(principalId)` from your admin service after
any mutation, in addition to the local `cache.invalidate(principalId)`.

---

## 7. Resource-level authorization

A permission alone is not always enough. For example, "document:write"
should be denied if the document is archived.

### Implement a ResourceAuthorizationPolicy

```java
@Component
public class DocumentAuthorizationPolicy implements ResourceAuthorizationPolicy<Document> {

  private final AuthorizationEngine engine;

  public DocumentAuthorizationPolicy(AuthorizationEngine engine) {
    this.engine = engine;
  }

  @Override
  public boolean isAuthorized(Principal principal, Document doc) {
    if (doc.isArchived()) {
      return doc.getOwner().equals(principal.getId())
          && engine.has(principal, "document:write");
    }
    return engine.has(principal, "document:write");
  }
}
```

### Use it in your service

```java
@Service
public class DocumentService {

  private final DocumentRepository docs;
  private final DocumentAuthorizationPolicy policy;

  public DocumentService(DocumentRepository docs, DocumentAuthorizationPolicy policy) {
    this.docs = docs;
    this.policy = policy;
  }

  public void update(UUID docId, DocumentUpdate body, Principal principal) {
    Document doc = docs.findById(docId).orElseThrow();
    if (!policy.isAuthorized(principal, doc)) {
      throw new PermissionDeniedException("document:write", null);
    }
    // ... apply update
  }
}
```

The policy composes the engine's permission check with a
resource-specific rule. The engine stays generic; the policy carries
your domain knowledge.

---

## 8. Auditing every decision

For compliance, you need to record every authorization decision to an
audit log.

### Implement AuthorizationAuditSink

```java
@Component
public class AuditLogAuthorizationSink implements AuthorizationAuditSink {

  private final AuditLogWriter writer;

  public AuditLogAuthorizationSink(AuditLogWriter writer) {
    this.writer = writer;
  }

  @Override
  public void record(AuthorizationDecision decision) {
    writer.append(
        AuditEntry.builder()
            .principalId(decision.principalId().toString())
            .permission(decision.permission())
            .scopeId(decision.scopeId().map(Object::toString).orElse(null))
            .decision(decision.granted() ? "ALLOW" : "DENY")
            .timestamp(Instant.now())
            .build());
  }
}
```

Register it as a bean and the Spring Boot starter will wire it into the
engine. Every `has`, `require`, `hasInScope`, and `requireInScope` call
will produce one audit entry.

### Performance note

The audit sink is called **synchronously** on every check. If your
audit writer is slow (e.g., a remote API), buffer it asynchronously
inside your `AuthorizationAuditSink` implementation — for example,
push entries onto an in-memory queue and drain them in a background
thread. Do not block the request thread on audit I/O.

### Sampling

If you only need to audit denials, filter inside your sink:

```java
@Override
public void record(AuthorizationDecision decision) {
  if (decision.granted()) {
    return; // only audit denials
  }
  writer.append(/* ... */);
}
```

---

## 9. Micrometer metrics in Spring Boot

You want to see cache hit/miss rates and resolution latency in your
monitoring system (Prometheus, Datadog, etc.).

### It is automatic

The Spring Boot starter registers `MicrometerHrbacMetrics` whenever a
`MeterRegistry` is on the classpath and `hrbac.metrics-enabled=true`
(the default). No code required.

### Exposed meters

| Meter | Type | Description |
|---|---|---|
| `hrbac.authz.permission_cache.hit` | Counter | Effective-permission cache hits |
| `hrbac.authz.permission_cache.miss` | Counter | Effective-permission cache misses |
| `hrbac.authz.permission_resolution` | Timer | Time spent resolving effective permissions |

### Prometheus example

With `spring-boot-starter-actuator` and `micrometer-registry-prometheus`
on the classpath, the meters are exposed at `/actuator/prometheus`.
A useful alert:

```yaml
- alert: HrbacCacheHitRateLow
  expr: |
    sum(rate(hrbac_authz_permission_cache_miss_total[5m]))
    /
    (sum(rate(hrbac_authz_permission_cache_hit_total[5m]))
     + sum(rate(hrbac_authz_permission_cache_miss_total[5m])))
    > 0.5
  for: 10m
  annotations:
    summary: "HRBAC cache hit rate below 50% for 10 minutes"
```

### Recording denials from a web filter

`MicrometerHrbacMetrics` also exposes `recordDenied(httpStatus, reason)`
for use in a Spring Security `AccessDeniedHandler` or `AuthenticationEntryPoint`:

```java
@Component
public class HrbacAccessDeniedHandler implements AccessDeniedHandler {

  private final MicrometerHrbacMetrics metrics;

  public HrbacAccessDeniedHandler(MicrometerHrbacMetrics metrics) {
    this.metrics = metrics;
  }

  @Override
  public void handle(HttpServletRequest req, HttpServletResponse res,
                     AccessDeniedException ex) {
    metrics.recordDenied(403, ex.getClass().getSimpleName());
    res.setStatus(403);
  }
}
```

This increments the `hrbac.authz.denied` counter with `status=403` and
`reason=AccessDeniedException` tags.

---

## 10. Migrating from flat RBAC to HRBAC

You have an existing RBAC system with flat roles (no inheritance) and
want to introduce hierarchy without downtime.

### Step 1 — Add the dependency, keep your existing resolver

Add `hrbac-core` and `hrbac-spring-boot-starter`. Implement
`PermissionResolver` against your existing tables (see scenario 5).
Your existing permission checks continue to work unchanged.

### Step 2 — Introduce parent relationships gradually

Add a `role_parents` table (or whatever your existing schema supports)
and start populating it. The resolver's recursive CTE picks up the new
relationships automatically — no code changes needed.

### Step 3 — Replace flat role assignments with hierarchical ones

Instead of assigning `ADMIN`, `EDITOR`, and `VIEWER` to a user, assign
only `ADMIN` and let inheritance grant the rest. Do this role by role,
user by user, with the cache invalidated after each change.

### Step 4 — Remove redundant permission grants

Once a role's permissions are fully inherited from a parent, remove the
redundant direct grants on the child role. The recursive CTE continues
to resolve the same effective permission set.

### Step 5 — (Optional) migrate to the neutral schema

If you want to consolidate on the library's schema, run the bundled
`V1__hrbac_schema.sql` migration, copy your data into the neutral
tables, and switch your resolver to `JpaPermissionResolver`. This step
is optional — the library works fine with your existing schema via a
custom resolver.

### Rollback safety

At every step, the engine's behavior is identical to the previous flat
RBAC system. You can pause or roll back at any point by removing parent
relationships and re-adding direct permission grants. The library does
not require a big-bang migration.
