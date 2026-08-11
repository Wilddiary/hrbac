package com.wilddiary.hrbac;

/**
 * No-op {@link HrbacMetrics}. Safe to share as a singleton.
 *
 * @since 0.1.0
 */
public final class NoopHrbacMetrics implements HrbacMetrics {

  /** Singleton instance. */
  public static final NoopHrbacMetrics INSTANCE = new NoopHrbacMetrics();

  private NoopHrbacMetrics() {}

  @Override
  public void recordCacheHit() {}

  @Override
  public void recordCacheMiss() {}

  @Override
  public void recordResolution(long nanos) {}
}
