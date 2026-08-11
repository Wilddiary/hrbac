package com.wilddiary.hrbac;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable record of an authorization decision.
 *
 * @param principalId the principal id (see {@link Principal#getId()})
 * @param permission the permission code checked
 * @param scopeId optional scope id
 * @param granted true if the decision was positive
 * @since 0.1.0
 */
public record AuthorizationDecision(
    Object principalId, String permission, Optional<Object> scopeId, boolean granted) {

  /**
   * Compact constructor — normalizes and validates.
   */
  public AuthorizationDecision {
    Objects.requireNonNull(principalId, "principalId");
    Objects.requireNonNull(permission, "permission");
    Objects.requireNonNull(scopeId, "scopeId");
  }

  /**
   * Convenience factory for a granted decision without a scope.
   *
   * @param principalId non-null principal id
   * @param permission non-null permission code
   * @return a granted decision with empty scope
   */
  public static AuthorizationDecision granted(Object principalId, String permission) {
    return new AuthorizationDecision(principalId, permission, Optional.empty(), true);
  }

  /**
   * Convenience factory for a denied decision without a scope.
   *
   * @param principalId non-null principal id
   * @param permission non-null permission code
   * @return a denied decision with empty scope
   */
  public static AuthorizationDecision denied(Object principalId, String permission) {
    return new AuthorizationDecision(principalId, permission, Optional.empty(), false);
  }
}
