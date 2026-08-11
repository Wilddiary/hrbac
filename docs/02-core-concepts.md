# 02 — Core concepts

This document describes the mental model behind Wild Diary HRBAC. Read
this once before integrating; everything else builds on it.

## The four primitives

### Principal

A `Principal` is an opaque identifier for the actor requesting access.
Typically a user id, a service account id, or an API key id. The library
deliberately does not model users, sessions, or tokens — that is your
application's job.

```java
public interface Principal {
  Object getId();
}
```

The `id` is `Object` so you can use a `String`, `UUID`, `Long`, or any
type your principal store uses. The engine and the resolver only ever
compare it with `equals` and use it as a map key, so any hashable type
works. The simplest implementation is a lambda: `() -> userId`.

### Role

A `Role` is a named bundle of permissions, optionally scoped. Roles
form a **directed acyclic graph (DAG)** via parent relationships. A role
inherits all permissions from its parents, transitively.

```java
public interface Role {
  Object getId();
  String getCode();                 // e.g., "ADMIN", "EDITOR"
  Optional<Object> getScopeId();    // empty for global roles
}
```

The library does not require you to load `Role` objects at check time.
The engine only needs the **resolved permission set** for a principal,
which the `PermissionResolver` produces. `Role` exists so that
administrative code (e.g., a role-management UI) can describe roles in a
typed way.

### Permission

A `Permission` is a fine-grained authorization code, conventionally a
`"<resource>:<action>"` string such as `"document:read"` or
`"billing:refund"`. The library treats permissions as opaque strings;
the meaning is a contract between your application and your role
definitions.

Conventions we recommend:

- Use `<resource>:<action>` for resource-scoped actions
  (`document:read`, `document:delete`).
- Use `<domain>:<verb>` for cross-cutting actions
  (`billing:refund`, `users:invite`).
- Use a wildcard `*` suffix for "all actions on this resource"
  (`document:*`) — but only if your `PermissionResolver` supports
  wildcards. The default resolver does not.

### Scope

A **scope** is an optional qualifier on a role assignment that limits
where the role's permissions apply. Common scopes are tenant id,
organization id, or project id. A principal may have `EDITOR` globally
and `ADMIN` scoped to tenant `t-123`.

The engine's `has(principal, permission)` checks **unscoped**
permissions; `hasInScope(principal, permission, scopeId)` checks
permissions that apply within a scope, including unscoped ones. See
[Scopes](#scopes) below.

## The engine

`AuthorizationEngine` is the only thing application code talks to at
check time.

```java
public interface AuthorizationEngine {

  boolean has(Principal principal, String permission);
  void    require(Principal principal, String permission);   // throws PermissionDeniedException

  boolean hasInScope(Principal principal, String permission, Object scopeId);
  void    requireInScope(Principal principal, String permission, Object scopeId);
}
```

`has(...)` returns a boolean. `require(...)` throws
`PermissionDeniedException` when denied. The scoped variants take an
extra `scopeId` argument; pass `null` to mean "any scope".

The default implementation, `DefaultAuthorizationEngine`, looks like
this in spirit:

```java
public boolean hasInScope(Principal principal, String permission, Object scopeId) {
  Set<String> effective = effectivePermissions(principal, scopeId);
  boolean granted = effective.contains(permission);
  auditSink.record(
      new AuthorizationDecision(principal.getId(), permission,
                                Optional.ofNullable(scopeId), granted));
  return granted;
}

private Set<String> effectivePermissions(Principal principal, Object scopeId) {
  // 1. check the cache (if any)
  // 2. on miss, call resolver.effectivePermissions(principal)
  // 3. populate cache
  // 4. record metrics (cache hit/miss, resolution duration)
  // 5. return the set
}
```

## The SPIs

### PermissionResolver

The only **mandatory** SPI. Given a `Principal`, return the set of
effective permission codes (including inherited ones). The JPA adapter
implements this with a recursive CTE; you can implement it against any
store.

```java
public interface PermissionResolver {
  Set<String> effectivePermissions(Principal principal);
  Set<String> effectivePermissionsInScope(Principal principal, Object scopeId);
}
```

### EffectivePermissionCache

Optional. Caches resolved permission sets per principal to avoid
re-running the resolver on every check. Two implementations ship:

- `InMemoryEffectivePermissionCache` — single-node, `ConcurrentHashMap`
  based. TTL is **not** enforced — entries live until invalidated.
- `RedisEffectivePermissionCache` — multi-node, JSON-serialized sets
  under `hrbac:authz:effective:<principalId>` with a TTL.

To disable caching entirely, pass `null` as the cache to the engine
constructor (or use the single-arg constructor).

```java
public interface EffectivePermissionCache {
  Optional<Set<String>> get(Object principalId);
  void put(Object principalId, Set<String> permissions, Duration ttl);
  void invalidate(Object principalId);
}
```

### HrbacMetrics

Optional. Records cache hits/misses and resolution duration. The
Spring Boot starter wires `MicrometerHrbacMetrics` automatically when a
`MeterRegistry` is present; otherwise the no-op implementation is used.

```java
public interface HrbacMetrics {
  void recordCacheHit();
  void recordCacheMiss();
  void recordResolution(long nanos);
}
```

### AuthorizationAuditSink

Optional. Records every decision for compliance. The default is a
no-op. Implement this to write to your audit log, SIEM, or event bus.

```java
public interface AuthorizationAuditSink {
  void record(AuthorizationDecision decision);
}
```

`AuthorizationDecision` is a Java `record` carrying `principalId`,
`permission`, `Optional<Object> scopeId`, and `boolean granted`.

### ResourceAuthorizationPolicy<T>

Optional. Composes with the engine for **resource-level** checks.
Use this when a permission alone is not enough — for example,
"document:write" should be denied if the document is archived.

```java
public interface ResourceAuthorizationPolicy<T> {
  boolean isAuthorized(Principal principal, T resource);
}
```

The library does not call this for you; you compose it in your
service: `engine.has(p, "document:write") && documentPolicy.isAuthorized(p, doc)`.
See [09 — Advanced topics](09-advanced-topics.md) for a worked example.

## Scopes

Scopes are the mechanism for multi-tenant or multi-project
authorization. A role assignment row has three interesting columns:

| Column | Meaning |
|---|---|
| `principal_id` | Who has the role |
| `role_id` | Which role |
| `scope_id` | Where the role applies (null = global) |

When the resolver computes `effectivePermissionsInScope(principal, scopeId)`:

1. It includes permissions from **all** role assignments where
   `scope_id IS NULL` (global roles).
2. It includes permissions from role assignments where
   `scope_id = scopeId` (scoped roles).
3. It walks the parent graph from each matched role and unions all
   ancestor permissions.

`hasInScope(principal, "document:write", "tenant-123")` therefore
returns `true` if the principal has `EDITOR` (or any ancestor of `EDITOR`)
either globally or scoped to `tenant-123`.

> **Note on the default engine + cache:** when caching is enabled, the
> engine caches the **union of all scopes** for a principal and does not
> re-filter by scope on a hit. The scoped resolver methods are only
> called when caching is disabled. For strict scope isolation with
> caching, encode scope in your permission codes (e.g.,
> `tenant-123:document:write`) or wrap the engine with a scope-aware
> decorator. See [09 — Advanced topics](09-advanced-topics.md).

## Caching semantics

The cache is keyed by principal id. On a cache hit, the resolver is
**not** called.

This means **the cache must be invalidated when permissions change**.
The library does not attempt to detect mutations; you must call
`cache.invalidate(principalId)` (or clear the whole cache) after any
administrative change to roles or assignments. The Spring Boot starter
exposes the cache as a bean so you can inject and invalidate it from
your admin services.

For multi-node deployments, use `RedisEffectivePermissionCache` so
all nodes share the same cache. Invalidation is still your
responsibility — either use Redis pub/sub to fan out invalidations, or
accept a TTL-based eventual consistency window.

## What the library does NOT do

To stay framework-neutral and composable, the library deliberately
omits:

- **Authentication.** It does not verify who the principal is. Wire
  your own auth (JWT, OAuth2, session, API key) and construct
  `Principal` from the authenticated identity.
- **User or session management.** `Principal` is just an id.
- **Role administration UI / API.** The JPA adapter exposes repositories
  you can build on, but the library ships no admin endpoints.
- **Permission definition validation.** The library does not check
  that a permission string is "known". You can enforce that in your
  resolver if you want.
- **Wildcards in permissions.** `document:*` is just a string unless
  your resolver interprets it. The default resolver does not.

These omissions are features: they keep the engine small, fast, and
free of opinions that would conflict with your domain.
