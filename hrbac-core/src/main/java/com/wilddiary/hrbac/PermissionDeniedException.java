package com.wilddiary.hrbac;

/**
 * Thrown by {@link AuthorizationEngine#require(Principal, String)} and
 * {@link AuthorizationEngine#requireInScope(Principal, String, Object)} when
 * the principal does not hold the required permission.
 *
 * <p>Consumers typically map this to an HTTP 403 in web layers. The
 * permission code is included for diagnostics; do not echo it back to
 * untrusted callers without redaction.
 *
 * @since 0.1.0
 */
public class PermissionDeniedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String permission;
  private final transient Object scopeId;

  /**
   * Construct a denial for a permission in any scope.
   *
   * @param permission the denied permission code
   */
  public PermissionDeniedException(String permission) {
    this(permission, null);
  }

  /**
   * Construct a denial for a permission in a specific scope.
   *
   * @param permission the denied permission code
   * @param scopeId optional scope id; null means "any scope"
   */
  public PermissionDeniedException(String permission, Object scopeId) {
    super(
        "Permission denied: "
            + permission
            + (scopeId == null ? "" : " in scope " + scopeId));
    this.permission = permission;
    this.scopeId = scopeId;
  }

  /**
   * The denied permission code.
   *
   * @return non-null permission code
   */
  public String getPermission() {
    return permission;
  }

  /**
   * The scope id, or null if the check was not scope-restricted.
   *
   * @return the scope id, or null
   */
  public Object getScopeId() {
    return scopeId;
  }
}
