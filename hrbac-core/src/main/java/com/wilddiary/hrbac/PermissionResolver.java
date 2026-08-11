package com.wilddiary.hrbac;

import java.util.Set;

/**
 * Resolves the effective set of permission codes for a {@link Principal},
 * after applying any role-parent inheritance rules.
 *
 * <p>Implementations are typically backed by a database (recursive CTE) or
 * an in-memory graph. The engine calls the resolver on a cache miss.
 *
 * @since 0.1.0
 */
public interface PermissionResolver {

  /**
   * All effective permission codes for the principal across all scopes.
   *
   * @param principal non-null principal
   * @return a non-null, possibly empty set of permission codes
   */
  Set<String> effectivePermissions(Principal principal);

  /**
   * Effective permission codes for the principal restricted to a scope.
   * Implementations that do not model scope should return the same set as
   * {@link #effectivePermissions(Principal)}.
   *
   * @param principal non-null principal
   * @param scopeId optional scope id; null means "all scopes"
   * @return a non-null, possibly empty set of permission codes
   */
  Set<String> effectivePermissionsInScope(Principal principal, Object scopeId);
}
