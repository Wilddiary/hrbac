package com.wilddiary.hrbac.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.wilddiary.hrbac.Principal;

/**
 * Integration test for {@link JpaPermissionResolver} against a real PostgreSQL via Testcontainers.
 * Flyway applies {@code V1__hrbac_schema.sql} on startup; the test seeds roles, parent links,
 * permissions, and assignments, then verifies the recursive CTE resolves effective permissions
 * including transitive parent-role inheritance.
 *
 * <p>Skipped automatically when Docker is not available (e.g., local dev without Docker Desktop
 * running). Runs in CI where Docker is available.
 *
 * @since 0.1.0
 */
@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnableAutoConfiguration
@EnableJpaRepositories(basePackageClasses = HrbacRoleRepository.class)
@org.springframework.boot.autoconfigure.domain.EntityScan(basePackageClasses = JpaRole.class)
@EnabledIf("isDockerAvailable")
class JpaPermissionResolverIntegrationTest {

  @SpringBootConfiguration
  static class TestApp {
    @Bean
    JpaPermissionResolver jpaPermissionResolver(HrbacRoleRepository roleRepository) {
      return new JpaPermissionResolver(roleRepository);
    }
  }

  @Container
  @SuppressWarnings("resource")
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>(
              DockerImageName.parse("postgres:16-alpine").asCompatibleSubstituteFor("postgres"))
          .withReuse(true);

  @DynamicPropertySource
  static void postgresProps(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    registry.add("spring.jpa.open-in-view", () -> "false");
  }

  /**
   * JUnit 5 {@code @EnabledIf} condition — checked before the test class lifecycle starts, so the
   * Spring context is never loaded when Docker is unavailable.
   */
  @SuppressWarnings("unused")
  private static boolean isDockerAvailable() {
    try {
      org.testcontainers.DockerClientFactory.instance().client().pingCmd().exec();
      return true;
    } catch (Throwable t) {
      return false;
    }
  }

  @Autowired private HrbacRoleRepository roleRepository;
  @Autowired private JpaPermissionResolver resolver;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void shouldResolveDirectPermissionsForPrincipal() {
    UUID principalId = UUID.randomUUID();
    UUID roleId = UUID.randomUUID();
    seedRole(roleId, null, "DIRECT_ROLE", "Direct role");
    seedPermission("doc:read", "Read documents", "doc");
    seedAssignment(principalId, roleId);
    seedRolePermission(roleId, "doc:read");

    Set<String> perms = resolver.effectivePermissions(principal(principalId));
    assertThat(perms).containsExactly("doc:read");
  }

  @Test
  void shouldResolveInheritedPermissionsFromParentRole() {
    UUID principalId = UUID.randomUUID();
    UUID childRoleId = UUID.randomUUID();
    UUID parentRoleId = UUID.randomUUID();
    UUID grandparentRoleId = UUID.randomUUID();

    seedRole(childRoleId, null, "CHILD", "Child role");
    seedRole(parentRoleId, null, "PARENT", "Parent role");
    seedRole(grandparentRoleId, null, "GRANDPARENT", "Grandparent role");

    seedPermission("doc:read", "Read", "doc");
    seedPermission("doc:write", "Write", "doc");
    seedPermission("doc:delete", "Delete", "doc");

    seedRolePermission(parentRoleId, "doc:read");
    seedRolePermission(grandparentRoleId, "doc:write");
    seedRolePermission(grandparentRoleId, "doc:delete");

    seedParent(childRoleId, parentRoleId);
    seedParent(parentRoleId, grandparentRoleId);

    seedAssignment(principalId, childRoleId);

    Set<String> perms = resolver.effectivePermissions(principal(principalId));
    assertThat(perms).containsExactlyInAnyOrder("doc:read", "doc:write", "doc:delete");
  }

  @Test
  void shouldReturnEmptySetForPrincipalWithNoAssignments() {
    Set<String> perms = resolver.effectivePermissions(principal(UUID.randomUUID()));
    assertThat(perms).isEmpty();
  }

  @Test
  void shouldResolvePermissionsInScopeFilteringGlobalAndScopedRoles() {
    UUID scopeA = UUID.randomUUID();
    UUID scopeB = UUID.randomUUID();
    UUID principalId = UUID.randomUUID();

    UUID globalRoleId = UUID.randomUUID();
    UUID scopedRoleIdA = UUID.randomUUID();
    UUID scopedRoleIdB = UUID.randomUUID();

    seedRole(globalRoleId, null, "GLOBAL", "Global role");
    seedRole(scopedRoleIdA, scopeA, "SCOPED_A", "Scoped to A");
    seedRole(scopedRoleIdB, scopeB, "SCOPED_B", "Scoped to B");

    seedPermission("doc:read", "Read", "doc");
    seedPermission("doc:write", "Write", "doc");
    seedPermission("doc:delete", "Delete", "doc");

    seedRolePermission(globalRoleId, "doc:read");
    seedRolePermission(scopedRoleIdA, "doc:write");
    seedRolePermission(scopedRoleIdB, "doc:delete");

    seedAssignment(principalId, globalRoleId);
    seedAssignment(principalId, scopedRoleIdA);
    seedAssignment(principalId, scopedRoleIdB);

    Set<String> allPerms = resolver.effectivePermissions(principal(principalId));
    assertThat(allPerms).containsExactlyInAnyOrder("doc:read", "doc:write", "doc:delete");

    Set<String> scopeAPerms = resolver.effectivePermissionsInScope(principal(principalId), scopeA);
    assertThat(scopeAPerms).containsExactlyInAnyOrder("doc:read", "doc:write");

    Set<String> scopeBPerms = resolver.effectivePermissionsInScope(principal(principalId), scopeB);
    assertThat(scopeBPerms).containsExactlyInAnyOrder("doc:read", "doc:delete");
  }

  @Test
  void shouldResolvePermissionsForStringPrincipalId() {
    UUID principalId = UUID.randomUUID();
    UUID roleId = UUID.randomUUID();
    seedRole(roleId, null, "STRING_ID_ROLE", "String id role");
    seedPermission("doc:read", "Read", "doc");
    seedAssignment(principalId, roleId);
    seedRolePermission(roleId, "doc:read");

    Principal stringPrincipal = () -> principalId.toString();
    Set<String> perms = resolver.effectivePermissions(stringPrincipal);
    assertThat(perms).containsExactly("doc:read");
  }

  private static Principal principal(UUID id) {
    return () -> id;
  }

  private void seedRole(UUID id, UUID scopeId, String code, String displayName) {
    roleRepository.save(
        new JpaRole(
            id,
            scopeId,
            code,
            displayName,
            "SYSTEM",
            java.time.Instant.now(),
            java.time.Instant.now()));
  }

  private void seedPermission(String code, String description, String scope) {
    jdbcTemplate.update(
        "INSERT INTO hrbac_permission (code, description, scope, display_order, created_at) "
            + "VALUES (?, ?, ?, 0, now()) ON CONFLICT (code) DO NOTHING",
        code,
        description,
        scope);
  }

  private void seedRolePermission(UUID roleId, String permissionCode) {
    jdbcTemplate.update(
        "INSERT INTO hrbac_role_permission (role_id, permission_code) VALUES (?, ?) "
            + "ON CONFLICT (role_id, permission_code) DO NOTHING",
        roleId,
        permissionCode);
  }

  private void seedParent(UUID childId, UUID parentId) {
    jdbcTemplate.update(
        "INSERT INTO hrbac_role_parent (child_id, parent_id) VALUES (?, ?) "
            + "ON CONFLICT (child_id, parent_id) DO NOTHING",
        childId,
        parentId);
  }

  private void seedAssignment(UUID principalId, UUID roleId) {
    jdbcTemplate.update(
        "INSERT INTO hrbac_principal_role (principal_id, role_id) VALUES (?, ?) "
            + "ON CONFLICT (principal_id, role_id) DO NOTHING",
        principalId,
        roleId);
  }
}
