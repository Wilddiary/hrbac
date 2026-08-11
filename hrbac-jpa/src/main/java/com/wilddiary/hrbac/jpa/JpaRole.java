package com.wilddiary.hrbac.jpa;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity for the {@code hrbac_role} table. A role is a named bundle of permissions, optionally
 * scoped to a scope id. Roles inherit permissions from parent roles via {@link JpaRoleParent}.
 *
 * @since 0.1.0
 */
@Entity
@Table(name = "hrbac_role")
public class JpaRole {

  @Id private UUID id;

  @Column(name = "scope_id")
  private UUID scopeId;

  @Column(nullable = false)
  private String code;

  @Column(name = "display_name", nullable = false)
  private String displayName;

  @Column(nullable = false)
  private String origin;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected JpaRole() {}

  /**
   * Construct a new role. Use {@link #createCustom(UUID, String, String)} or {@link
   * #createSystem(UUID, String, String)} for production construction.
   */
  public JpaRole(
      UUID id,
      UUID scopeId,
      String code,
      String displayName,
      String origin,
      Instant createdAt,
      Instant updatedAt) {
    this.id = id;
    this.scopeId = scopeId;
    this.code = code;
    this.displayName = displayName;
    this.origin = origin;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  /** Factory for a custom (org-scoped) role. */
  public static JpaRole createCustom(UUID scopeId, String code, String displayName) {
    Instant now = Instant.now();
    return new JpaRole(UUID.randomUUID(), scopeId, code, displayName, "CUSTOM", now, now);
  }

  /** Factory for a system (global) role. */
  public static JpaRole createSystem(UUID id, String code, String displayName) {
    Instant now = Instant.now();
    return new JpaRole(id, null, code, displayName, "SYSTEM", now, now);
  }

  /** Update display name and refresh {@code updated_at}. */
  public void updateDisplayName(String displayName) {
    this.displayName = displayName;
    this.updatedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getScopeId() {
    return scopeId;
  }

  public String getCode() {
    return code;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getOrigin() {
    return origin;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
