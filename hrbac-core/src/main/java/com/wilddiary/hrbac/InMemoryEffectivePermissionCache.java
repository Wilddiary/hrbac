package com.wilddiary.hrbac;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process {@link EffectivePermissionCache} for single-node and dev
 * deployments. Thread-safe via {@link ConcurrentHashMap}. TTL is not
 * enforced — entries live until explicitly invalidated or the process
 * exits.
 *
 * @since 0.1.0
 */
public final class InMemoryEffectivePermissionCache implements EffectivePermissionCache {

  private final Map<Object, Set<String>> cache = new ConcurrentHashMap<>();

  @Override
  public Optional<Set<String>> get(Object principalId) {
    return Optional.ofNullable(cache.get(principalId)).map(Set::copyOf);
  }

  @Override
  public void put(Object principalId, Set<String> permissions, Duration ttl) {
    cache.put(principalId, Set.copyOf(permissions));
  }

  @Override
  public void invalidate(Object principalId) {
    cache.remove(principalId);
  }

  /** Test and diagnostics helper — not part of the SPI contract. */
  public boolean contains(Object principalId) {
    return cache.containsKey(principalId);
  }

  /** Clears all entries — for integration tests when HRBAC rows are reset directly. */
  public void clear() {
    cache.clear();
  }
}
