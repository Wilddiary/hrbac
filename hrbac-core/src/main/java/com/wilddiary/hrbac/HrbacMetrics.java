package com.wilddiary.hrbac;

/**
 * Optional metrics hook for the engine. Implementations are typically
 * backed by Micrometer; a no-op default is provided.
 *
 * @since 0.1.0
 */
public interface HrbacMetrics {

  /** Record a cache hit on effective permission resolution. */
  void recordCacheHit();

  /** Record a cache miss on effective permission resolution. */
  void recordCacheMiss();

  /**
   * Record the total wall-clock duration of one permission resolution.
   *
   * @param nanos resolution duration in nanoseconds
   */
  void recordResolution(long nanos);
}
