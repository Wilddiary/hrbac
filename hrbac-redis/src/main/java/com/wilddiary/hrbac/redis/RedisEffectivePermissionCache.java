package com.wilddiary.hrbac.redis;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wilddiary.hrbac.EffectivePermissionCache;

/**
 * Redis-backed {@link EffectivePermissionCache}. Stores permission sets as JSON under {@code
 * hrbac:authz:effective:<principalId>} with a TTL.
 *
 * <p>Cache failures (serialization, connection) are swallowed: the cache is best-effort and the
 * engine falls through to the resolver on a miss.
 *
 * @since 0.1.0
 */
public final class RedisEffectivePermissionCache implements EffectivePermissionCache {

  /** Default Redis key prefix. */
  public static final String DEFAULT_KEY_PREFIX = "hrbac:authz:effective:";

  private static final TypeReference<HashSet<String>> HASH_SET_TYPE = new TypeReference<>() {};

  private final StringRedisTemplate redis;
  private final ObjectMapper objectMapper;
  private final String keyPrefix;

  /**
   * Construct with the default key prefix.
   *
   * @param redis non-null Redis template
   * @param objectMapper non-null Jackson mapper
   */
  public RedisEffectivePermissionCache(StringRedisTemplate redis, ObjectMapper objectMapper) {
    this(redis, objectMapper, DEFAULT_KEY_PREFIX);
  }

  /**
   * Construct with a custom key prefix (useful for multi-tenant deployments).
   *
   * @param redis non-null Redis template
   * @param objectMapper non-null Jackson mapper
   * @param keyPrefix non-null key prefix; must end with a separator
   */
  public RedisEffectivePermissionCache(
      StringRedisTemplate redis, ObjectMapper objectMapper, String keyPrefix) {
    this.redis = Objects.requireNonNull(redis, "redis");
    this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
    this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
  }

  @Override
  public Optional<Set<String>> get(Object principalId) {
    String raw = redis.opsForValue().get(key(principalId));
    if (raw == null || raw.isBlank()) {
      return Optional.empty();
    }
    try {
      HashSet<String> parsed = objectMapper.readValue(raw, HASH_SET_TYPE);
      return Optional.of(parsed);
    } catch (Exception e) {
      return Optional.empty();
    }
  }

  @Override
  public void put(Object principalId, Set<String> permissions, Duration ttl) {
    try {
      String json = objectMapper.writeValueAsString(permissions);
      if (ttl == null || ttl.isZero() || ttl.isNegative()) {
        redis.opsForValue().set(key(principalId), json);
      } else {
        redis.opsForValue().set(key(principalId), json, ttl);
      }
    } catch (Exception ignored) {
      // cache is best-effort
    }
  }

  @Override
  public void invalidate(Object principalId) {
    redis.delete(key(principalId));
  }

  private String key(Object principalId) {
    return keyPrefix + principalId;
  }
}
