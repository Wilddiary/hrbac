package com.wilddiary.hrbac;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

class DefaultAuthorizationEngineTest {

  private static Principal principal(String id) {
    return () -> id;
  }

  private static PermissionResolver resolverReturning(Set<String> codes) {
    return new PermissionResolver() {
      @Override
      public Set<String> effectivePermissions(Principal p) {
        return codes;
      }

      @Override
      public Set<String> effectivePermissionsInScope(Principal p, Object scopeId) {
        return codes;
      }
    };
  }

  @Test
  void shouldReturnTrueWhenPrincipalHoldsPermission() {
    var engine = new DefaultAuthorizationEngine(resolverReturning(Set.of("doc:read")));
    assertThat(engine.has(principal("u1"), "doc:read")).isTrue();
  }

  @Test
  void shouldReturnFalseWhenPrincipalDoesNotHoldPermission() {
    var engine = new DefaultAuthorizationEngine(resolverReturning(Set.of("doc:read")));
    assertThat(engine.has(principal("u1"), "doc:write")).isFalse();
  }

  @Test
  void shouldThrowWhenRequirePermissionNotHeld() {
    var engine = new DefaultAuthorizationEngine(resolverReturning(Set.of("doc:read")));
    assertThatThrownBy(() -> engine.require(principal("u1"), "doc:write"))
        .isInstanceOf(PermissionDeniedException.class)
        .hasMessageContaining("doc:write");
  }

  @Test
  void shouldNotThrowWhenRequirePermissionHeld() {
    var engine = new DefaultAuthorizationEngine(resolverReturning(Set.of("doc:read")));
    engine.require(principal("u1"), "doc:read");
  }

  @Test
  void shouldUseCacheOnSecondCall() {
    var resolver =
        new PermissionResolver() {
          int calls = 0;

          @Override
          public Set<String> effectivePermissions(Principal p) {
            calls++;
            return Set.of("doc:read");
          }

          @Override
          public Set<String> effectivePermissionsInScope(Principal p, Object scopeId) {
            return effectivePermissions(p);
          }

          int callCount() {
            return calls;
          }
        };
    var cache = new InMemoryEffectivePermissionCache();
    var engine =
        new DefaultAuthorizationEngine(
            resolver,
            cache,
            NoopHrbacMetrics.INSTANCE,
            NoopAuthorizationAuditSink.INSTANCE,
            java.time.Duration.ofMinutes(5));

    engine.has(principal("u1"), "doc:read");
    engine.has(principal("u1"), "doc:read");

    assertThat(resolver.callCount()).isEqualTo(1);
    assertThat(cache.contains("u1")).isTrue();
  }

  @Test
  void shouldInvalidateCacheOnDemand() {
    var resolver = resolverReturning(Set.of("doc:read"));
    var cache = new InMemoryEffectivePermissionCache();
    var engine =
        new DefaultAuthorizationEngine(
            resolver,
            cache,
            NoopHrbacMetrics.INSTANCE,
            NoopAuthorizationAuditSink.INSTANCE,
            java.time.Duration.ofMinutes(5));

    engine.has(principal("u1"), "doc:read");
    cache.invalidate("u1");
    assertThat(cache.contains("u1")).isFalse();
  }

  @Test
  void shouldRecordAuditDecision() {
    var audit =
        new AuthorizationAuditSink() {
          AuthorizationDecision last;

          @Override
          public void record(AuthorizationDecision decision) {
            last = decision;
          }
        };
    var engine =
        new DefaultAuthorizationEngine(
            resolverReturning(Set.of("doc:read")),
            null,
            NoopHrbacMetrics.INSTANCE,
            audit,
            java.time.Duration.ZERO);

    engine.has(principal("u1"), "doc:read");
    assertThat(audit.last).isNotNull();
    assertThat(audit.last.granted()).isTrue();
    assertThat(audit.last.permission()).isEqualTo("doc:read");
    assertThat(audit.last.scopeId()).isEqualTo(Optional.empty());
  }

  @Test
  void shouldRejectNullArguments() {
    var engine = new DefaultAuthorizationEngine(resolverReturning(Set.of()));
    assertThatThrownBy(() -> engine.has(null, "doc:read")).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> engine.has(principal("u1"), null))
        .isInstanceOf(NullPointerException.class);
  }
}
