package com.wilddiary.hrbac;

/**
 * A fine-grained permission code (e.g., {@code document:read}). Permissions
 * are assigned to {@link Role roles} and resolved transitively through
 * parent-role inheritance.
 *
 * @since 0.1.0
 */
public interface Permission {

  /**
   * The permission code. Codes are opaque strings; consumers are free to use
   * {@code namespace:action} conventions.
   *
   * @return non-null permission code
   */
  String getCode();

  /**
   * Optional grouping for catalog display (e.g., {@code document},
   * {@code identity}).
   *
   * @return the scope, or {@code Optional.empty()} if not grouped
   */
  java.util.Optional<String> getScope();
}
