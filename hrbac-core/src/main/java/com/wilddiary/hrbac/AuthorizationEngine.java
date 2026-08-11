package com.wilddiary.hrbac;

/**
 * Authorization API on top of a {@link PermissionResolver}. The engine answers
 * {@code has(...)} questions and throws {@link PermissionDeniedException}
 * from {@code require(...} variants.
 *
 * <p>Resource-level checks (e.g., "is this tenant in the principal's arc?")
 * are intentionally out of scope for the engine; compose with a
 * {@link ResourceAuthorizationPolicy} for those.
 *
 * @since 0.1.0
 */
public interface AuthorizationEngine {

  /**
   * Does the principal hold the given permission in any scope?
   *
   * @param principal non-null principal
   * @param permission non-null permission code
   * @return true if the permission is held
   */
  boolean has(Principal principal, String permission);

  /**
   * Throw {@link PermissionDeniedException} if the principal does not hold
   * the permission in any scope.
   *
   * @param principal non-null principal
   * @param permission non-null permission code
   * @throws PermissionDeniedException if the permission is not held
   */
  void require(Principal principal, String permission);

  /**
   * Does the principal hold the permission within a specific scope?
   *
   * @param principal non-null principal
   * @param permission non-null permission code
   * @param scopeId optional scope id; null means "any scope"
   * @return true if the permission is held in the scope
   */
  boolean hasInScope(Principal principal, String permission, Object scopeId);

  /**
   * Throw {@link PermissionDeniedException} if the principal does not hold
   * the permission within the scope.
   *
   * @param principal non-null principal
   * @param permission non-null permission code
   * @param scopeId optional scope id; null means "any scope"
   * @throws PermissionDeniedException if the permission is not held in scope
   */
  void requireInScope(Principal principal, String permission, Object scopeId);
}
