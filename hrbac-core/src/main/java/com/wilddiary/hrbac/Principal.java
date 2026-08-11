package com.wilddiary.hrbac;

/**
 * The actor requesting authorization. Identified by an opaque {@link #getId()
 * id} so the library does not impose a principal storage model on consumers.
 *
 * <p>Implementations should be immutable and have value semantics for
 * {@code equals}/{@code hashCode}.
 *
 * @since 0.1.0
 */
public interface Principal {

  /**
   * Stable identifier of the principal. Used as the cache key for effective
   * permissions.
   *
   * @return a non-null identifier with stable {@code equals}/{@code hashCode}
   */
  Object getId();
}
