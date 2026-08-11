package com.wilddiary.hrbac.jpa;

/**
 * Default {@link HrbacSchemaCustomizer} using the neutral {@code hrbac_*} table and column names
 * from {@code V1__hrbac_schema.sql}.
 *
 * @since 0.1.0
 */
public final class DefaultSchemaCustomizer implements HrbacSchemaCustomizer {

  @Override
  public String roleTable() {
    return "hrbac_role";
  }

  @Override
  public String roleParentTable() {
    return "hrbac_role_parent";
  }

  @Override
  public String permissionTable() {
    return "hrbac_permission";
  }

  @Override
  public String rolePermissionTable() {
    return "hrbac_role_permission";
  }

  @Override
  public String principalRoleTable() {
    return "hrbac_principal_role";
  }

  @Override
  public String roleIdColumn() {
    return "id";
  }

  @Override
  public String roleScopeIdColumn() {
    return "scope_id";
  }

  @Override
  public String roleCodeColumn() {
    return "code";
  }

  @Override
  public String parentChildColumn() {
    return "child_id";
  }

  @Override
  public String parentParentColumn() {
    return "parent_id";
  }

  @Override
  public String permissionCodeColumn() {
    return "permission_code";
  }

  @Override
  public String principalIdColumn() {
    return "principal_id";
  }
}
