package com.wilddiary.hrbac;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * Optional cache for effective permission sets. The engine consults the cache before invoking the
 * {@link PermissionResolver} on a miss.
 *
 * <p>Implementations must be thread-safe. Cache misses return {@link Optional#empty()} so the
 * engine can fall through to the resolver.
 *
 * @since 0.1.0
 */
public interface EffectivePermissionCache {

  /**
   * Look up cached effective permissions for a principal.
   *
   * @param principalId non-null principal id (see {@link Principal#getId()})
   * @return the cached permission set, or {@code Optional.empty()} on miss
   */
  Optional<Set<String>> get(Object principalId);

  /**
   * Store effective permissions for a principal with a TTL.
   *
   * @param principalId non-null principal id
   * @param permissions non-null, immutable permission set
   * @param ttl time-to-live; implementations may ignore if not supported
   */
  void put(Object principalId, Set<String> permissions, Duration ttl);

  /**
   * Invalidate the cache entry for a principal. Required after any mutation that affects the
   * principal's effective permissions (role assignment, role parent change, permission grant
   * change).
   *
   * @param principalId non-null principal id
   */
  void invalidate(Object principalId);
}
