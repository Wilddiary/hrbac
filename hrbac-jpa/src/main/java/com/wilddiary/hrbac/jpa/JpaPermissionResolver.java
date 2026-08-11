package com.wilddiary.hrbac.jpa;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;

import com.wilddiary.hrbac.PermissionResolver;
import com.wilddiary.hrbac.Principal;

/**
 * JPA-backed {@link PermissionResolver}. Delegates to {@link
 * HrbacRoleRepository#findEffectivePermissionCodes(UUID)} for the recursive CTE.
 *
 * <p>This resolver assumes principal ids are {@link UUID}. Adopters with non-UUID principal ids
 * should wrap this resolver with an adapter that translates their principal id type to UUID.
 *
 * @since 0.1.0
 */
public class JpaPermissionResolver implements PermissionResolver {

  private final HrbacRoleRepository roleRepository;

  /**
   * Construct the resolver.
   *
   * @param roleRepository non-null repository
   */
  public JpaPermissionResolver(HrbacRoleRepository roleRepository) {
    this.roleRepository = Objects.requireNonNull(roleRepository, "roleRepository");
  }

  @Override
  @Transactional(readOnly = true)
  public Set<String> effectivePermissions(Principal principal) {
    UUID principalId = asUuid(principal.getId());
    return new HashSet<>(roleRepository.findEffectivePermissionCodes(principalId));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<String> effectivePermissionsInScope(Principal principal, Object scopeId) {
    UUID principalId = asUuid(principal.getId());
    if (scopeId == null) {
      return new HashSet<>(roleRepository.findEffectivePermissionCodes(principalId));
    }
    UUID scopeUuid = asUuid(scopeId);
    return new HashSet<>(
        roleRepository.findEffectivePermissionCodesInScope(principalId, scopeUuid));
  }

  private static UUID asUuid(Object id) {
    if (id == null) {
      throw new IllegalArgumentException("principal id must not be null");
    }
    if (id instanceof UUID u) {
      return u;
    }
    return UUID.fromString(id.toString());
  }
}
