package com.wilddiary.hrbac.jpa;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link JpaRole}. Includes the recursive
 * CTE that resolves effective permissions for a principal, walking
 * {@code hrbac_role_parent} ancestors transitively.
 *
 * <p>The CTE is portable SQL that works on PostgreSQL 13+. Adopters on
 * other databases may need to override the query in a subclass.
 *
 * @since 0.1.0
 */
public interface HrbacRoleRepository extends JpaRepository<JpaRole, UUID> {

  /**
   * Resolve the effective set of permission codes for a principal: direct
   * {@code hrbac_principal_role} rows plus any {@code hrbac_role_parent}
   * ancestors, unioned with their {@code hrbac_role_permission} grants.
   *
   * <p>This is the algorithm any HRBAC engine needs. It is the direct
   * port of the Nexus {@code AccessRoleRepository.findEffectivePermissionCodesByUserId}
   * recursive CTE, generalized to neutral table names.
   *
   * @param principalId the principal id
   * @return a non-null, possibly empty list of distinct permission codes
   */
  @Query(
      value =
          """
          WITH RECURSIVE inherited_roles AS (
              SELECT pr.role_id AS id
              FROM hrbac_principal_role pr
              WHERE pr.principal_id = :principalId
              UNION
              SELECT rp.parent_id
              FROM hrbac_role_parent rp
              INNER JOIN inherited_roles ir ON rp.child_id = ir.id
          )
          SELECT DISTINCT rperm.permission_code
          FROM inherited_roles ir
          INNER JOIN hrbac_role_permission rperm ON rperm.role_id = ir.id
          """,
      nativeQuery = true)
  List<String> findEffectivePermissionCodes(@Param("principalId") UUID principalId);

  /**
   * Resolve the effective set of permission codes for a principal within
   * a single scope. Roles whose scope id matches the given scope (or are
   * global) are included.
   *
   * @param principalId the principal id
   * @param scopeId the scope id
   * @return a non-null, possibly empty list of distinct permission codes
   */
  @Query(
      value =
          """
          WITH RECURSIVE inherited_roles AS (
              SELECT pr.role_id AS id
              FROM hrbac_principal_role pr
              WHERE pr.principal_id = :principalId
              UNION
              SELECT rp.parent_id
              FROM hrbac_role_parent rp
              INNER JOIN inherited_roles ir ON rp.child_id = ir.id
          )
          SELECT DISTINCT rperm.permission_code
          FROM inherited_roles ir
          INNER JOIN hrbac_role r ON r.id = ir.id
          INNER JOIN hrbac_role_permission rperm ON rperm.role_id = ir.id
          WHERE r.scope_id IS NULL OR r.scope_id = :scopeId
          """,
      nativeQuery = true)
  List<String> findEffectivePermissionCodesInScope(
      @Param("principalId") UUID principalId, @Param("scopeId") UUID scopeId);

  /**
   * Find a role by code within a scope (or global if scopeId is null).
   *
   * @param code the role code
   * @param scopeId the scope id, or null for global
   * @return the role, if present
   */
  Optional<JpaRole> findByCodeAndScopeId(String code, UUID scopeId);

  /**
   * List all role codes for a principal (direct assignments only; no
   * parent inheritance).
   *
   * @param principalId the principal id
   * @return a non-null set of role codes
   */
  @Query(
      "SELECT r.code FROM JpaRole r JOIN JpaPrincipalRole pr ON r.id = pr.roleId WHERE pr.principalId = :principalId")
  Set<String> findDirectRoleCodesForPrincipal(@Param("principalId") UUID principalId);
}
