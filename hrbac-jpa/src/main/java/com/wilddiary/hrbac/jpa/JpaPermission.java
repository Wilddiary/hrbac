package com.wilddiary.hrbac.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity for the {@code hrbac_permission} catalog. Permissions are immutable catalog rows;
 * Flyway seeds them and consumers add new ones via migrations.
 *
 * @since 0.1.0
 */
@Entity
@Table(name = "hrbac_permission")
public class JpaPermission {

  @Id
  @Column(length = 128, nullable = false)
  private String code;

  @Column(nullable = false)
  private String description;

  @Column(length = 64, nullable = false)
  private String scope;

  @Column(name = "ui_surface", length = 128)
  private String uiSurface;

  @Column(name = "display_order", nullable = false)
  private int displayOrder;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected JpaPermission() {}

  /**
   * Construct a catalog row. Flyway seeds rows independently of JPA; this constructor is for tests
   * and programmatic use.
   *
   * @param code permission code
   * @param description human-readable description
   * @param scope optional grouping
   * @param uiSurface optional UI surface label
   * @param displayOrder display order
   * @param createdAt creation timestamp
   */
  public JpaPermission(
      String code,
      String description,
      String scope,
      String uiSurface,
      int displayOrder,
      Instant createdAt) {
    this.code = code;
    this.description = description;
    this.scope = scope;
    this.uiSurface = uiSurface;
    this.displayOrder = displayOrder;
    this.createdAt = createdAt;
  }

  public String getCode() {
    return code;
  }

  public String getDescription() {
    return description;
  }

  public String getScope() {
    return scope;
  }

  public String getUiSurface() {
    return uiSurface;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
