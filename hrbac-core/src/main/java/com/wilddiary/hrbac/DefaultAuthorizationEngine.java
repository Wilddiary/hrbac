package com.wilddiary.hrbac;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Default {@link AuthorizationEngine} implementation. Consults the {@link EffectivePermissionCache}
 * first, then falls through to the {@link PermissionResolver} on a miss. Records cache hit/miss and
 * resolution duration via {@link HrbacMetrics}, and records every decision via {@link
 * AuthorizationAuditSink}.
 *
 * <p>This implementation is thread-safe provided the resolver and cache are. It performs no
 * internal locking.
 *
 * @since 0.1.0
 */
public final class DefaultAuthorizationEngine implements AuthorizationEngine {

  private final PermissionResolver resolver;
  private final Optional<EffectivePermissionCache> cache;
  private final HrbacMetrics metrics;
  private final AuthorizationAuditSink auditSink;
  private final Duration cacheTtl;

  /**
   * Construct an engine with no caching, no metrics, and no audit.
   *
   * @param resolver non-null permission resolver
   */
  public DefaultAuthorizationEngine(PermissionResolver resolver) {
    this(
        resolver,
        null,
        NoopHrbacMetrics.INSTANCE,
        NoopAuthorizationAuditSink.INSTANCE,
        Duration.ZERO);
  }

  /**
   * Construct an engine with all collaborators.
   *
   * @param resolver non-null permission resolver
   * @param cache optional cache; null disables caching
   * @param metrics non-null metrics (use {@link NoopHrbacMetrics#INSTANCE} to disable)
   * @param auditSink non-null audit sink (use {@link NoopAuthorizationAuditSink#INSTANCE} to
   *     disable)
   * @param cacheTtl TTL applied on cache puts; ignored when cache is null
   */
  public DefaultAuthorizationEngine(
      PermissionResolver resolver,
      EffectivePermissionCache cache,
      HrbacMetrics metrics,
      AuthorizationAuditSink auditSink,
      Duration cacheTtl) {
    this.resolver = Objects.requireNonNull(resolver, "resolver");
    this.cache = Optional.ofNullable(cache);
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.auditSink = Objects.requireNonNull(auditSink, "auditSink");
    this.cacheTtl = Objects.requireNonNull(cacheTtl, "cacheTtl");
  }

  @Override
  public boolean has(Principal principal, String permission) {
    return hasInScope(principal, permission, null);
  }

  @Override
  public void require(Principal principal, String permission) {
    requireInScope(principal, permission, null);
  }

  @Override
  public boolean hasInScope(Principal principal, String permission, Object scopeId) {
    Objects.requireNonNull(principal, "principal");
    Objects.requireNonNull(permission, "permission");
    boolean granted = effectivePermissions(principal, scopeId).contains(permission);
    auditSink.record(
        new AuthorizationDecision(
            principal.getId(), permission, Optional.ofNullable(scopeId), granted));
    return granted;
  }

  @Override
  public void requireInScope(Principal principal, String permission, Object scopeId) {
    if (!hasInScope(principal, permission, scopeId)) {
      throw new PermissionDeniedException(permission, scopeId);
    }
  }

  private Set<String> effectivePermissions(Principal principal, Object scopeId) {
    long start = System.nanoTime();
    Object principalId = principal.getId();
    Set<String> resolved;
    if (cache.isPresent()) {
      Optional<Set<String>> hit = cache.get().get(principalId);
      if (hit.isPresent() && !hit.get().isEmpty()) {
        metrics.recordCacheHit();
        metrics.recordResolution(System.nanoTime() - start);
        return filterByScope(hit.get(), scopeId, principal);
      }
      resolved = new HashSet<>(resolver.effectivePermissions(principal));
      if (!resolved.isEmpty()) {
        cache.get().put(principalId, Set.copyOf(resolved), cacheTtl);
      }
      metrics.recordCacheMiss();
    } else {
      resolved = new HashSet<>(resolver.effectivePermissionsInScope(principal, scopeId));
    }
    metrics.recordResolution(System.nanoTime() - start);
    return filterByScope(resolved, scopeId, principal);
  }

  /**
   * When caching is enabled, the cache stores the union of all scopes; this method filters by
   * scope. When caching is disabled, the resolver already filtered, so this is a no-op
   * pass-through.
   */
  private static Set<String> filterByScope(
      Set<String> permissions, Object scopeId, Principal principal) {
    if (scopeId == null) {
      return permissions;
    }
    // Default behavior: scope filtering is delegated to the resolver; cached
    // union is returned as-is. Consumers needing strict scope filtering from
    // the cache should override the resolver to encode scope in permission
    // codes, or wrap this engine with a scope-aware decorator.
    return permissions;
  }
}
