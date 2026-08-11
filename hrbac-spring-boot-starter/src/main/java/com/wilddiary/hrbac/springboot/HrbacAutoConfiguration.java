package com.wilddiary.hrbac.springboot;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wilddiary.hrbac.AuthorizationAuditSink;
import com.wilddiary.hrbac.AuthorizationEngine;
import com.wilddiary.hrbac.DefaultAuthorizationEngine;
import com.wilddiary.hrbac.EffectivePermissionCache;
import com.wilddiary.hrbac.HrbacMetrics;
import com.wilddiary.hrbac.InMemoryEffectivePermissionCache;
import com.wilddiary.hrbac.NoopAuthorizationAuditSink;
import com.wilddiary.hrbac.NoopHrbacMetrics;
import com.wilddiary.hrbac.PermissionResolver;
import com.wilddiary.hrbac.jpa.HrbacRoleRepository;
import com.wilddiary.hrbac.jpa.JpaPermissionResolver;
import com.wilddiary.hrbac.redis.RedisEffectivePermissionCache;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Spring Boot auto-configuration for HRBAC. Wires the {@link AuthorizationEngine} and its
 * collaborators with {@code @ConditionalOnMissingBean} so consumers can override any bean.
 *
 * <p>Cache type is selected by {@code hrbac.cache.type}: {@code none} (default), {@code memory}, or
 * {@code redis} (requires spring-data-redis on the classpath).
 *
 * <p>The JPA {@link PermissionResolver} is registered when {@link HrbacRoleRepository} is on the
 * classpath. Consumers without JPA must supply their own {@link PermissionResolver} bean.
 *
 * @since 0.1.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HrbacProperties.class)
@ConditionalOnClass(AuthorizationEngine.class)
public class HrbacAutoConfiguration {

  /**
   * JPA-backed permission resolver. Active when the JPA adapter is on the classpath and no other
   * {@link PermissionResolver} is registered.
   *
   * @param roleRepository the role repository
   * @return a JPA-backed resolver
   */
  @Bean
  @ConditionalOnClass(HrbacRoleRepository.class)
  @ConditionalOnMissingBean(PermissionResolver.class)
  public PermissionResolver jpaPermissionResolver(HrbacRoleRepository roleRepository) {
    return new JpaPermissionResolver(roleRepository);
  }

  /**
   * In-memory cache. Active when {@code hrbac.cache.type=memory} and no other {@link
   * EffectivePermissionCache} is registered.
   *
   * @return an in-memory cache
   */
  @Bean
  @ConditionalOnProperty(prefix = "hrbac.cache", name = "type", havingValue = "memory")
  @ConditionalOnMissingBean(EffectivePermissionCache.class)
  public EffectivePermissionCache inMemoryEffectivePermissionCache() {
    return new InMemoryEffectivePermissionCache();
  }

  /**
   * Redis cache. Active when {@code hrbac.cache.type=redis}, {@link StringRedisTemplate} is on the
   * classpath, and no other {@link EffectivePermissionCache} is registered.
   *
   * @param redis Redis template
   * @param objectMapper Jackson mapper
   * @return a Redis-backed cache
   */
  @Bean
  @ConditionalOnProperty(prefix = "hrbac.cache", name = "type", havingValue = "redis")
  @ConditionalOnClass(StringRedisTemplate.class)
  @ConditionalOnMissingBean(EffectivePermissionCache.class)
  public EffectivePermissionCache redisEffectivePermissionCache(
      StringRedisTemplate redis, ObjectMapper objectMapper) {
    return new RedisEffectivePermissionCache(redis, objectMapper);
  }

  /**
   * Micrometer-backed metrics. Active when a {@link MeterRegistry} is available and {@code
   * hrbac.metrics-enabled=true}.
   *
   * @param meterRegistry Micrometer registry
   * @return a Micrometer-backed metrics adapter
   */
  @Bean
  @ConditionalOnBean(MeterRegistry.class)
  @ConditionalOnProperty(
      prefix = "hrbac",
      name = "metrics-enabled",
      havingValue = "true",
      matchIfMissing = true)
  @ConditionalOnMissingBean(HrbacMetrics.class)
  public HrbacMetrics micrometerHrbacMetrics(MeterRegistry meterRegistry) {
    return new MicrometerHrbacMetrics(meterRegistry);
  }

  /**
   * Authorization engine. Wires the resolver, optional cache, metrics, and audit sink. Active when
   * no other {@link AuthorizationEngine} is registered.
   *
   * @param resolver permission resolver
   * @param cacheProvider optional cache
   * @param metricsProvider metrics (defaults to no-op)
   * @param auditSinkProvider audit sink (defaults to no-op)
   * @param properties HRBAC properties
   * @return a default authorization engine
   */
  @Bean
  @ConditionalOnMissingBean(AuthorizationEngine.class)
  public AuthorizationEngine authorizationEngine(
      PermissionResolver resolver,
      ObjectProvider<EffectivePermissionCache> cacheProvider,
      ObjectProvider<HrbacMetrics> metricsProvider,
      ObjectProvider<AuthorizationAuditSink> auditSinkProvider,
      HrbacProperties properties) {
    HrbacMetrics metrics = metricsProvider.getIfAvailable();
    if (metrics == null) {
      metrics = NoopHrbacMetrics.INSTANCE;
    }
    AuthorizationAuditSink auditSink = auditSinkProvider.getIfAvailable();
    if (auditSink == null) {
      auditSink = NoopAuthorizationAuditSink.INSTANCE;
    }
    EffectivePermissionCache cache = cacheProvider.getIfAvailable();
    return new DefaultAuthorizationEngine(
        resolver, cache, metrics, auditSink, properties.getCache().getTtl());
  }
}
