# 04 — Spring Boot starter

The `hrbac-spring-boot-starter` module auto-configures the
`AuthorizationEngine` and its collaborators. Add it to your Spring Boot
app, declare a `PermissionResolver` (or pull in `hrbac-jpa`), and inject
the engine.

## Dependencies

```xml
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
<!-- Optional: JPA adapter provides a PermissionResolver automatically -->
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-jpa</artifactId>
</dependency>
<!-- Optional: Redis cache, required when hrbac.cache.type=redis -->
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-redis</artifactId>
</dependency>
```

## What the auto-configuration does

`HrbacAutoConfiguration` registers the following beans, each guarded by
`@ConditionalOnMissingBean` so you can override any of them:

| Bean | Condition | Default |
|---|---|---|
| `PermissionResolver` (JPA) | `HrbacRoleRepository` on classpath and no other `PermissionResolver` bean | `JpaPermissionResolver` |
| `EffectivePermissionCache` | `hrbac.cache.type=memory` or `redis` and no other cache bean | `InMemoryEffectivePermissionCache` or `RedisEffectivePermissionCache` |
| `HrbacMetrics` | `MeterRegistry` present and `hrbac.metrics-enabled=true` | `MicrometerHrbacMetrics` |
| `AuthorizationEngine` | No other `AuthorizationEngine` bean | `DefaultAuthorizationEngine` |

`AuthorizationAuditSink` is **not** auto-configured — the no-op default
is used. Register your own bean to record decisions.

## Configuration properties

All properties are prefixed with `hrbac`.

```yaml
hrbac:
  metrics-enabled: true        # Micrometer metrics; requires a MeterRegistry
  audit-enabled: true          # honoured by your AuthorizationAuditSink impl
  cache:
    type: none                 # none | memory | redis
    ttl: 10m                   # TTL applied on cache puts
    metrics-enabled: true      # (informational) cache metrics sub-flag
```

### `hrbac.cache.type`

| Value | Behavior | Requires |
|---|---|---|
| `none` (default) | No caching; resolver is called on every check | nothing |
| `memory` | `InMemoryEffectivePermissionCache` (single-node) | nothing |
| `redis` | `RedisEffectivePermissionCache` (multi-node, TTL-enforced) | `spring-data-redis` on classpath |

### `hrbac.cache.ttl`

A `Duration`. Used by the Redis cache to set the Redis key TTL. The
in-memory cache **does not** enforce TTL — entries live until
invalidated. Default: `10m`.

## Using the engine

```java
package com.example.myapp;

import com.wilddiary.hrbac.AuthorizationEngine;
import com.wilddiary.hrbac.PermissionDeniedException;
import com.wilddiary.hrbac.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

  private final AuthorizationEngine authz;

  public DocumentController(AuthorizationEngine authz) {
    this.authz = authz;
  }

  @PostMapping("/{id}")
  public Document update(@PathVariable String id, @RequestBody DocumentUpdate body,
                         @RequestHeader("X-User-Id") String userId) {
    Principal principal = () -> userId;
    authz.require(principal, "document:write");   // throws 403-equivalent if denied
    // ... business logic
  }
}
```

## Overriding beans

### Custom PermissionResolver

If you have an existing schema or a non-JPA store, supply your own
`PermissionResolver` bean. The auto-configuration will skip its JPA
default.

```java
@Configuration
public class MyAuthzConfig {

  @Bean
  PermissionResolver permissionResolver(MyUserStore store) {
    return new MyStoreBackedPermissionResolver(store);
  }
}
```

### Custom cache

```java
@Bean
EffectivePermissionCache myCache(MyCacheClient client) {
  return new MyCustomCache(client);
}
```

### Custom audit sink

```java
@Bean
AuthorizationAuditSink auditSink(AuditLogger logger) {
  return decision -> logger.log(
      decision.principalId(),
      decision.permission(),
      decision.scopeId().orElse(null),
      decision.granted() ? "ALLOW" : "DENY");
}
```

### Custom engine

If you need to wrap the engine (e.g., to add scope-aware filtering on
cache hits), define your own `AuthorizationEngine` bean. The
auto-configuration will step aside.

```java
@Bean
AuthorizationEngine engine(PermissionResolver resolver,
                           EffectivePermissionCache cache,
                           HrbacMetrics metrics,
                           AuthorizationAuditSink audit,
                           HrbacProperties properties) {
  return new ScopeAwareAuthorizationEngine(
      resolver, cache, metrics, audit, properties.getCache().getTtl());
}
```

## Disabling the auto-configuration

To exclude the HRBAC auto-configuration entirely:

```java
@SpringBootApplication(exclude = HrbacAutoConfiguration.class)
public class MyApp { ... }
```

Or via property:

```yaml
spring:
  autoconfigure:
    exclude: com.wilddiary.hrbac.springboot.HrbacAutoConfiguration
```

## Flyway and the JPA adapter

When you use `hrbac-jpa`, the neutral schema migration
(`V1__hrbac_schema.sql`) ships inside the jar. Spring Boot's Flyway
auto-configuration will pick it up automatically if your
`spring.flyway.locations` includes `classpath:db/migration` (the
default). No extra configuration is required.

If you want to manage the migration yourself, copy the SQL into your
own `src/main/resources/db/migration` directory and disable the
bundled migration by setting `spring.flyway.locations` to your own
directory only.
