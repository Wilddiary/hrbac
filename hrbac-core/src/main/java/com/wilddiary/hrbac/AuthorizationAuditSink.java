package com.wilddiary.hrbac;

/**
 * Optional audit sink. Implementations append to an audit log; a no-op
 * default is provided.
 *
 * @since 0.1.0
 */
public interface AuthorizationAuditSink {

  /**
   * Record an authorization decision (positive or negative).
   *
   * @param decision non-null decision
   */
  void record(AuthorizationDecision decision);
}
