package com.wilddiary.hrbac.jpa;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/**
 * JPA entity for the {@code hrbac_role_permission} link table. A row grants a permission to a role.
 *
 * @since 0.1.0
 */
@Entity
@Table(name = "hrbac_role_permission")
@IdClass(JpaRolePermission.Pk.class)
public class JpaRolePermission {

  @Id
  @Column(name = "role_id")
  private UUID roleId;

  @Id
  @Column(name = "permission_code")
  private String permissionCode;

  protected JpaRolePermission() {}

  /**
   * Construct a grant.
   *
   * @param roleId the role id
   * @param permissionCode the permission code
   */
  public JpaRolePermission(UUID roleId, String permissionCode) {
    this.roleId = roleId;
    this.permissionCode = permissionCode;
  }

  public UUID getRoleId() {
    return roleId;
  }

  public String getPermissionCode() {
    return permissionCode;
  }

  /** Composite primary key for {@link JpaRolePermission}. */
  public static final class Pk implements Serializable {
    private static final long serialVersionUID = 1L;

    private UUID roleId;
    private String permissionCode;

    protected Pk() {}

    /**
     * Construct a composite key.
     *
     * @param roleId role id
     * @param permissionCode permission code
     */
    public Pk(UUID roleId, String permissionCode) {
      this.roleId = roleId;
      this.permissionCode = permissionCode;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (o == null || getClass() != o.getClass()) {
        return false;
      }
      Pk that = (Pk) o;
      return Objects.equals(roleId, that.roleId)
          && Objects.equals(permissionCode, that.permissionCode);
    }

    @Override
    public int hashCode() {
      return Objects.hash(roleId, permissionCode);
    }
  }
}
