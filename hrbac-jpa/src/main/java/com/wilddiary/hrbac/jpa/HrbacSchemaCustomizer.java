package com.wilddiary.hrbac.jpa;

/**
 * SPI for customizing the neutral HRBAC schema names. Adopters who already
 * have a role/permission schema can implement this to map the resolver's
 * queries to their existing table and column names without modifying the
 * library.
 *
 * @since 0.1.0
 */
public interface HrbacSchemaCustomizer {

  /**
   * Default customizer using the neutral {@code hrbac_*} table names.
   */
  HrbacSchemaCustomizer DEFAULT = new DefaultSchemaCustomizer();

  /**
   * @return the role table name
   */
  String roleTable();

  /**
   * @return the role-parent link table name
   */
  String roleParentTable();

  /**
   * @return the permission catalog table name
   */
  String permissionTable();

  /**
   * @return the role-permission link table name
   */
  String rolePermissionTable();

  /**
   * @return the principal-role assignment table name
   */
  String principalRoleTable();

  /**
   * @return the role id column name
   */
  String roleIdColumn();

  /**
   * @return the role scope id column name
   */
  String roleScopeIdColumn();

  /**
   * @return the role code column name
   */
  String roleCodeColumn();

  /**
   * @return the child role id column name in the parent link table
   */
  String parentChildColumn();

  /**
   * @return the parent role id column name in the parent link table
   */
  String parentParentColumn();

  /**
   * @return the permission code column name
   */
  String permissionCodeColumn();

  /**
   * @return the principal id column name in the assignment table
   */
  String principalIdColumn();
}
