package com.wilddiary.hrbac;

/**
 * Optional second-layer authorization policy for resource-level checks
 * (e.g., "is this tenant in the principal's arc?").
 *
 * <p>The {@link AuthorizationEngine} answers permission-level questions;
 * this policy answers resource-level questions. Compose them in the
 * consumer: {@code engine.has(p, "tenant:read") && policy.isAuthorized(p, tenant)}.
 *
 * @param <T> the resource type
 * @since 0.1.0
 */
public interface ResourceAuthorizationPolicy<T> {

  /**
   * Is the principal authorized to access the resource?
   *
   * @param principal non-null principal
   * @param resource the resource being accessed
   * @return true if access is authorized
   */
  boolean isAuthorized(Principal principal, T resource);
}
