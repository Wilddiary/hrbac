package com.wilddiary.hrbac.springboot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.TestPropertySource;

import com.wilddiary.hrbac.AuthorizationEngine;
import com.wilddiary.hrbac.DefaultAuthorizationEngine;
import com.wilddiary.hrbac.EffectivePermissionCache;
import com.wilddiary.hrbac.HrbacMetrics;
import com.wilddiary.hrbac.InMemoryEffectivePermissionCache;
import com.wilddiary.hrbac.NoopHrbacMetrics;
import com.wilddiary.hrbac.PermissionResolver;
import com.wilddiary.hrbac.Principal;

/**
 * Verifies {@link HrbacAutoConfiguration} wires beans correctly for each {@code hrbac.cache.type}
 * value and that consumer-provided beans override the auto-configured defaults via
 * {@code @ConditionalOnMissingBean}.
 *
 * @since 0.1.0
 */
final class HrbacAutoConfigurationTest {

  private HrbacAutoConfigurationTest() {}

  /** Shared stub resolver used by all nested test apps. */
  static final PermissionResolver STUB_RESOLVER =
      new PermissionResolver() {
        @Override
        public Set<String> effectivePermissions(Principal principal) {
          return Set.of();
        }

        @Override
        public Set<String> effectivePermissionsInScope(Principal principal, Object scopeId) {
          return Set.of();
        }
      };

  /**
   * With {@code hrbac.cache.type=memory}, the auto-config should register an {@link
   * InMemoryEffectivePermissionCache} and wire the engine with it.
   */
  @Nested
  @SpringBootTest
  @TestPropertySource(properties = "hrbac.cache.type=memory")
  class MemoryCacheWiringTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
      @Bean
      PermissionResolver permissionResolver() {
        return STUB_RESOLVER;
      }
    }

    @Autowired private AuthorizationEngine engine;
    @Autowired private EffectivePermissionCache cache;

    @Test
    void shouldRegisterInMemoryCache() {
      assertThat(cache).isInstanceOf(InMemoryEffectivePermissionCache.class);
    }

    @Test
    void shouldRegisterDefaultEngine() {
      assertThat(engine).isInstanceOf(DefaultAuthorizationEngine.class);
    }
  }

  /**
   * With {@code hrbac.cache.type=none} (default), no cache bean should be registered; the engine
   * should still be present and functional.
   */
  @Nested
  @SpringBootTest
  @TestPropertySource(properties = "hrbac.cache.type=none")
  class NoCacheWiringTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
      @Bean
      PermissionResolver permissionResolver() {
        return STUB_RESOLVER;
      }
    }

    @Autowired private AuthorizationEngine engine;

    @Autowired(required = false)
    private EffectivePermissionCache cache;

    @Test
    void shouldNotRegisterCache() {
      assertThat(cache).isNull();
    }

    @Test
    void shouldStillRegisterEngine() {
      assertThat(engine).isNotNull();
    }
  }

  /** Consumer-provided beans should override the auto-configured ones. */
  @Nested
  @SpringBootTest
  @TestPropertySource(properties = "hrbac.cache.type=memory")
  class ConsumerOverrideTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
      @Bean
      PermissionResolver permissionResolver() {
        return STUB_RESOLVER;
      }

      @Bean
      AuthorizationEngine customEngine(PermissionResolver resolver) {
        return new DefaultAuthorizationEngine(resolver);
      }

      @Bean
      EffectivePermissionCache customCache() {
        return new InMemoryEffectivePermissionCache();
      }

      @Bean
      HrbacMetrics customMetrics() {
        return NoopHrbacMetrics.INSTANCE;
      }
    }

    @Autowired private AuthorizationEngine engine;
    @Autowired private EffectivePermissionCache cache;
    @Autowired private HrbacMetrics metrics;

    @Test
    void consumerEngineShouldWin() {
      assertThat(engine).isInstanceOf(DefaultAuthorizationEngine.class);
    }

    @Test
    void consumerCacheShouldWin() {
      assertThat(cache).isInstanceOf(InMemoryEffectivePermissionCache.class);
    }

    @Test
    void consumerMetricsShouldWin() {
      assertThat(metrics).isSameAs(NoopHrbacMetrics.INSTANCE);
    }
  }
}
