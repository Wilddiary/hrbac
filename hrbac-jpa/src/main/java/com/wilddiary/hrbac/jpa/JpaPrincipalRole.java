package com.wilddiary.hrbac.jpa;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/**
 * JPA entity for the {@code hrbac_principal_role} assignment table. A row assigns a role to a
 * principal. {@code principal_id} has no FK by default; adopters add one pointing at their own
 * principal table via migration.
 *
 * @since 0.1.0
 */
@Entity
@Table(name = "hrbac_principal_role")
@IdClass(JpaPrincipalRole.Pk.class)
public class JpaPrincipalRole {

  @Id
  @Column(name = "principal_id")
  private UUID principalId;

  @Id
  @Column(name = "role_id")
  private UUID roleId;

  @Column(name = "assigned_at", nullable = false)
  private Instant assignedAt;

  protected JpaPrincipalRole() {}

  /**
   * Construct an assignment.
   *
   * @param principalId the principal id
   * @param roleId the role id
   */
  public JpaPrincipalRole(UUID principalId, UUID roleId) {
    this.principalId = principalId;
    this.roleId = roleId;
    this.assignedAt = Instant.now();
  }

  public UUID getPrincipalId() {
    return principalId;
  }

  public UUID getRoleId() {
    return roleId;
  }

  public Instant getAssignedAt() {
    return assignedAt;
  }

  /** Composite primary key for {@link JpaPrincipalRole}. */
  public static final class Pk implements Serializable {
    private static final long serialVersionUID = 1L;

    private UUID principalId;
    private UUID roleId;

    protected Pk() {}

    /**
     * Construct a composite key.
     *
     * @param principalId principal id
     * @param roleId role id
     */
    public Pk(UUID principalId, UUID roleId) {
      this.principalId = principalId;
      this.roleId = roleId;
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
      return Objects.equals(principalId, that.principalId) && Objects.equals(roleId, that.roleId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(principalId, roleId);
    }
  }
}
