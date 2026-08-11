package com.wilddiary.hrbac;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

class InMemoryEffectivePermissionCacheTest {

  @Test
  void shouldReturnEmptyOnMiss() {
    var cache = new InMemoryEffectivePermissionCache();
    assertThat(cache.get("u1")).isEmpty();
  }

  @Test
  void shouldReturnStoredSetOnHit() {
    var cache = new InMemoryEffectivePermissionCache();
    cache.put("u1", Set.of("doc:read", "doc:write"), Duration.ofMinutes(5));
    Optional<Set<String>> hit = cache.get("u1");
    assertThat(hit).isPresent();
    assertThat(hit.get()).containsExactlyInAnyOrder("doc:read", "doc:write");
  }

  @Test
  void shouldReturnImmutableSet() {
    var cache = new InMemoryEffectivePermissionCache();
    cache.put("u1", Set.of("doc:read"), Duration.ofMinutes(5));
    Set<String> hit = cache.get("u1").orElseThrow();
    assertThatThrownBy(() -> hit.add("doc:write"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void shouldInvalidateEntry() {
    var cache = new InMemoryEffectivePermissionCache();
    cache.put("u1", Set.of("doc:read"), Duration.ofMinutes(5));
    cache.invalidate("u1");
    assertThat(cache.contains("u1")).isFalse();
    assertThat(cache.get("u1")).isEmpty();
  }

  @Test
  void shouldClearAll() {
    var cache = new InMemoryEffectivePermissionCache();
    cache.put("u1", Set.of("doc:read"), Duration.ofMinutes(5));
    cache.put("u2", Set.of("doc:write"), Duration.ofMinutes(5));
    cache.clear();
    assertThat(cache.contains("u1")).isFalse();
    assertThat(cache.contains("u2")).isFalse();
  }
}
