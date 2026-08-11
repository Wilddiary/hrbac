package com.wilddiary.hrbac.springboot;

import java.util.concurrent.TimeUnit;

import com.wilddiary.hrbac.AuthorizationDecision;
import com.wilddiary.hrbac.HrbacMetrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Micrometer-backed {@link HrbacMetrics}. Records cache hit/miss counters and a resolution timer
 * under the {@code hrbac.authz.*} meter names.
 *
 * @since 0.1.0
 */
public final class MicrometerHrbacMetrics implements HrbacMetrics {

  static final String CACHE_HIT_METER = "hrbac.authz.permission_cache.hit";
  static final String CACHE_MISS_METER = "hrbac.authz.permission_cache.miss";
  static final String RESOLUTION_TIMER = "hrbac.authz.permission_resolution";
  static final String DENIED_COUNTER = "hrbac.authz.denied";

  private final Counter cacheHits;
  private final Counter cacheMisses;
  private final Timer resolutionTimer;
  private final MeterRegistry meterRegistry;

  /**
   * Construct the metrics adapter.
   *
   * @param meterRegistry non-null Micrometer registry
   */
  public MicrometerHrbacMetrics(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
    this.cacheHits =
        Counter.builder(CACHE_HIT_METER)
            .description("HRBAC effective-permission cache hits")
            .register(meterRegistry);
    this.cacheMisses =
        Counter.builder(CACHE_MISS_METER)
            .description("HRBAC effective-permission cache misses")
            .register(meterRegistry);
    this.resolutionTimer =
        Timer.builder(RESOLUTION_TIMER)
            .description("HRBAC effective permission resolution duration")
            .register(meterRegistry);
  }

  @Override
  public void recordCacheHit() {
    cacheHits.increment();
  }

  @Override
  public void recordCacheMiss() {
    cacheMisses.increment();
  }

  @Override
  public void recordResolution(long nanos) {
    resolutionTimer.record(nanos, TimeUnit.NANOSECONDS);
  }

  /**
   * Record an authorization denial. Only {@code 401} and {@code 403} are counted; other statuses
   * are ignored.
   *
   * @param httpStatus HTTP status code (401 or 403)
   * @param reason optional reason label
   */
  public void recordDenied(int httpStatus, String reason) {
    if (httpStatus != 401 && httpStatus != 403) {
      return;
    }
    meterRegistry
        .counter(DENIED_COUNTER, "status", String.valueOf(httpStatus), "reason", safeReason(reason))
        .increment();
  }

  /**
   * Record an authorization decision (positive or negative). Maps {@link
   * AuthorizationDecision#granted()} false to a {@code 403} denial.
   *
   * @param decision non-null decision
   */
  public void recordDecision(AuthorizationDecision decision) {
    if (!decision.granted()) {
      recordDenied(403, decision.permission());
    }
  }

  private static String safeReason(String reason) {
    return reason == null ? "unknown" : reason;
  }
}
