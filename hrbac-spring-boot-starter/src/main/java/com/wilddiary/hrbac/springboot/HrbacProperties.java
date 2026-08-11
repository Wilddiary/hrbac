package com.wilddiary.hrbac.springboot;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the HRBAC Spring Boot starter. Bound to the
 * {@code hrbac.*} prefix.
 *
 * @since 0.1.0
 */
@ConfigurationProperties(prefix = "hrbac")
public class HrbacProperties {

  /**
   * Effective-permission cache configuration.
   */
  private Cache cache = new Cache();

  /**
   * Whether to enable Micrometer-backed {@code HrbacMetrics}. Default
   * {@code true} when a {@code MeterRegistry} is available.
   */
  private boolean metricsEnabled = true;

  /**
   * Whether to record every authorization decision to the audit sink.
   * Default {@code true} when an {@code AuthorizationAuditSink} bean is
   * present.
   */
  private boolean auditEnabled = true;

  public Cache getCache() {
    return cache;
  }

  public void setCache(Cache cache) {
    this.cache = cache;
  }

  public boolean isMetricsEnabled() {
    return metricsEnabled;
  }

  public void setMetricsEnabled(boolean metricsEnabled) {
    this.metricsEnabled = metricsEnabled;
  }

  public boolean isAuditEnabled() {
    return auditEnabled;
  }

  public void setAuditEnabled(boolean auditEnabled) {
    this.auditEnabled = auditEnabled;
  }

  /** Cache configuration. */
  public static class Cache {

    /**
     * Cache type. {@code none} disables caching, {@code memory} uses
     * {@code InMemoryEffectivePermissionCache}, {@code redis} uses
     * {@code RedisEffectivePermissionCache} (requires spring-data-redis).
     */
    private CacheType type = CacheType.NONE;

    /**
     * TTL applied on cache puts.
     */
    private Duration ttl = Duration.ofMinutes(10);

    /**
     * Whether to record cache hit/miss metrics. Only meaningful when
     * {@link #metricsEnabled} is also true.
     */
    private boolean metricsEnabled = true;

    public CacheType getType() {
      return type;
    }

    public void setType(CacheType type) {
      this.type = type;
    }

    public Duration getTtl() {
      return ttl;
    }

    public void setTtl(Duration ttl) {
      this.ttl = ttl;
    }

    public boolean isMetricsEnabled() {
      return metricsEnabled;
    }

    public void setMetricsEnabled(boolean metricsEnabled) {
      this.metricsEnabled = metricsEnabled;
    }
  }

  /** Cache type selector. */
  public enum CacheType {
    NONE,
    MEMORY,
    REDIS
  }
}
