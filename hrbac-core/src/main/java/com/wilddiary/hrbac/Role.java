package com.wilddiary.hrbac;

/**
 * A named bundle of permissions, optionally scoped to a scope id (e.g., an
 * organization or tenant). Roles inherit permissions from parent roles
 * transitively.
 *
 * @since 0.1.0
 */
public interface Role {

  /**
   * Stable identifier of the role.
   *
   * @return a non-null identifier with stable {@code equals}/{@code hashCode}
   */
  Object getId();

  /**
   * Human-readable, unique-within-scope role code (e.g., {@code ADMIN}).
   *
   * @return non-null role code
   */
  String getCode();

  /**
   * Optional scope id (e.g., an organization id). Roles with a null scope are
   * global/system roles.
   *
   * @return the scope id, or {@code Optional.empty()} for global roles
   */
  java.util.Optional<Object> getScopeId();
}
