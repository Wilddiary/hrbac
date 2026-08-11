package com.wilddiary.hrbac;

/**
 * No-op {@link AuthorizationAuditSink}. Safe to share as a singleton.
 *
 * @since 0.1.0
 */
public final class NoopAuthorizationAuditSink implements AuthorizationAuditSink {

  /** Singleton instance. */
  public static final NoopAuthorizationAuditSink INSTANCE = new NoopAuthorizationAuditSink();

  private NoopAuthorizationAuditSink() {}

  @Override
  public void record(AuthorizationDecision decision) {}
}
