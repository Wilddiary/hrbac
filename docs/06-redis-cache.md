# 06 — Redis cache

The `hrbac-redis` module provides `RedisEffectivePermissionCache`, a
multi-node `EffectivePermissionCache` backed by Redis. Use it when your
application runs more than one instance and you want all instances to
share the same cache.

## When to use it

| Deployment | Recommended cache |
|---|---|
| Single instance, dev, test | `InMemoryEffectivePermissionCache` (`hrbac.cache.type=memory`) |
| Multiple instances, no Redis | `none` (disable caching; resolver runs per request) |
| Multiple instances, Redis available | `RedisEffectivePermissionCache` (`hrbac.cache.type=redis`) |

## Dependencies

```xml
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-redis</artifactId>
</dependency>
<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
```

`hrbac-redis` brings `spring-data-redis` as a transitive dependency.
Spring Boot's Redis auto-configuration will provide a
`StringRedisTemplate` bean.

## Configuration

```yaml
hrbac:
  cache:
    type: redis
    ttl: 10m

spring:
  data:
    redis:
      host: localhost
      port: 6379
      # ... other Redis connection settings
```

The Spring Boot starter will register `RedisEffectivePermissionCache`
automatically when `hrbac.cache.type=redis` and a `StringRedisTemplate`
is on the classpath.

## How it stores data

Permission sets are serialized as JSON arrays of strings under the key
`hrbac:authz:effective:<principalId>`:

```
hrbac:authz:effective:f47ac10b-58cc-4372-a567-0e02b2c3d479
  -> ["document:read","document:write","billing:refund"]
```

The TTL is set on each `put` from `hrbac.cache.ttl`. Redis enforces the
TTL; entries expire automatically.

## Customizing the key prefix

For multi-tenant deployments where one Redis instance serves multiple
applications, use a custom key prefix to avoid collisions:

```java
@Bean
EffectivePermissionCache redisCache(StringRedisTemplate redis, ObjectMapper mapper) {
  return new RedisEffectivePermissionCache(
      redis, mapper, "myapp:authz:effective:");
}
```

(Define this bean to override the auto-configured one.)

## Failure semantics

`RedisEffectivePermissionCache` is **best-effort**:

- On a Redis connection failure or serialization error, `get` returns
  `Optional.empty()` and `put` is a no-op. The engine falls through to
  the resolver on a miss.
- The cache never throws. This makes it safe to use even when Redis is
  briefly unavailable.

This is the right trade-off for authorization: it is better to do
extra resolver work than to fail a permission check because the cache
was unavailable.

## Invalidation

Redis does not push invalidation events to clients. After a mutation
that affects a principal's permissions, you must call
`cache.invalidate(principalId)` explicitly:

```java
@Service
public class RoleAssignmentService {

  private final HrbacRoleRepository roles;
  private final EffectivePermissionCache cache;

  public RoleAssignmentService(HrbacRoleRepository roles, EffectivePermissionCache cache) {
    this.roles = roles;
    this.cache = cache;
  }

  @Transactional
  public void assign(UUID principalId, UUID roleId) {
    // ... persist assignment ...
    cache.invalidate(principalId);
  }
}
```

For fan-out invalidation across nodes, you have two options:

1. **Accept TTL-based eventual consistency.** Set a short TTL
   (e.g., 1 minute). Stale entries self-expire within the TTL window.
2. **Use Redis pub/sub.** Publish invalidation events on a channel; each
   node subscribes and calls `cache.invalidate(principalId)` when it
   receives an event. The library does not ship this for you, but it is
   straightforward to add with `RedisMessageListenerContainer`.

## Serialization

The cache uses Jackson (`ObjectMapper`) to serialize and deserialize
permission sets as `HashSet<String>`. The Spring Boot starter injects
the context's `ObjectMapper` automatically. If you have a customized
`ObjectMapper`, it will be used.

If you need a different serialization format, implement
`EffectivePermissionCache` directly with your own serializer.
