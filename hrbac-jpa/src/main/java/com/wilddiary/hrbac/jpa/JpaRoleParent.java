package com.wilddiary.hrbac.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * JPA entity for the {@code hrbac_role_parent} link table. A row means
 * {@code child} role inherits all permissions from {@code parent} role,
 * transitively.
 *
 * @since 0.1.0
 */
@Entity
@Table(name = "hrbac_role_parent")
@IdClass(JpaRoleParent.Pk.class)
public class JpaRoleParent {

  @Id
  @Column(name = "child_id")
  private UUID childId;

  @Id
  @Column(name = "parent_id")
  private UUID parentId;

  protected JpaRoleParent() {}

  /**
   * Construct a parent link.
   *
   * @param childId the inheriting role id
   * @param parentId the inherited-from role id
   */
  public JpaRoleParent(UUID childId, UUID parentId) {
    this.childId = childId;
    this.parentId = parentId;
  }

  public UUID getChildId() {
    return childId;
  }

  public UUID getParentId() {
    return parentId;
  }

  /** Composite primary key for {@link JpaRoleParent}. */
  public static final class Pk implements Serializable {
    private static final long serialVersionUID = 1L;

    private UUID childId;
    private UUID parentId;

    protected Pk() {}

    /**
     * Construct a composite key.
     *
     * @param childId child role id
     * @param parentId parent role id
     */
    public Pk(UUID childId, UUID parentId) {
      this.childId = childId;
      this.parentId = parentId;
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
      return Objects.equals(childId, that.childId) && Objects.equals(parentId, that.parentId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(childId, parentId);
    }
  }
}
