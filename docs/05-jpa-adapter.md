# 05 — JPA adapter

The `hrbac-jpa` module provides a JPA-backed `PermissionResolver`
implementation, a neutral database schema, and a Flyway migration that
creates it. It is the fastest way to get HRBAC running in a Spring Boot
application with a relational database.

## Schema

The neutral schema, created by `V1__hrbac_schema.sql`, consists of five
tables:

```
hrbac_permission           — permission catalog (code, description, scope, ui_surface, display_order)
hrbac_role                 — roles (id, scope_id, code, display_name, origin)
hrbac_role_parent          — role inheritance edges (child_id, parent_id)
hrbac_role_permission      — grants (role_id, permission_code)
hrbac_principal_role       — assignments (principal_id, role_id, assigned_at)
```

Key properties:

- `hrbac_role.scope_id` is nullable. NULL means "global" (applies in
  every scope).
- `hrbac_role_parent` is a link table with a CHECK constraint that
  `child_id <> parent_id` (no self-loops).
- `hrbac_principal_role.principal_id` has **no foreign key**. This is
  deliberate: it lets you wire the library to your own principal table
  (users, service accounts, etc.) without modifying the migration.

### Unique role code within a scope

A partial unique index ensures role codes are unique within a scope:

```sql
CREATE UNIQUE INDEX uq_hrbac_role_scope_code
    ON hrbac_role (COALESCE(scope_id, '00000000-0000-0000-0000-000000000000'), code);
```

The `COALESCE` trick lets PostgreSQL enforce uniqueness on NULL
`scope_id` (global roles), which a plain `UNIQUE` constraint would not.

## The recursive CTE

Effective permissions are resolved by a single recursive CTE in
`HrbacRoleRepository`:

```sql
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
```

The scoped variant adds a join to `hrbac_role` and a `WHERE` clause
that includes global roles (`scope_id IS NULL`) and roles scoped to the
given `scopeId`.

This CTE is portable PostgreSQL 13+ SQL. Adopters on other databases
may need to override the query in a subclass.

## Principal id type

`JpaPermissionResolver` assumes principal ids are `UUID`. The
`asUuid` helper accepts `UUID`, `String` (parsed via
`UUID.fromString`), or any object whose `toString()` is a valid UUID
string.

If your principal ids are not UUIDs (e.g., `Long` or a custom type),
you have two options:

1. **Adapt at the Principal level.** Construct `Principal` instances
   with `UUID` ids in your auth layer, mapping from your real id type.
2. **Wrap the resolver.** Implement `PermissionResolver` and delegate
   to `JpaPermissionResolver` after translating the id.

## Customizing the schema

### Option A — use the bundled migration as-is

Add `hrbac-jpa` to your dependencies. Spring Boot's Flyway
auto-configuration will run `V1__hrbac_schema.sql` automatically. Your
principal table is unaffected; you just write the principal id into
`hrbac_principal_role.principal_id`.

### Option B — point the resolver at your existing schema

If you already have role, permission, and assignment tables with
different names, implement `HrbacSchemaCustomizer` to remap table and
column names. The resolver's native queries are templated with the
customizer's values.

```java
package com.example.myapp;

import com.wilddiary.hrbac.jpa.HrbacSchemaCustomizer;

public class MySchemaCustomizer implements HrbacSchemaCustomizer {

  @Override public String roleTable()             { return "my_roles"; }
  @Override public String roleParentTable()       { return "my_role_parents"; }
  @Override public String permissionTable()      { return "my_permissions"; }
  @Override public String rolePermissionTable()  { return "my_role_permissions"; }
  @Override public String principalRoleTable()   { return "my_user_roles"; }

  @Override public String roleIdColumn()         { return "role_id"; }
  @Override public String roleScopeIdColumn()    { return "org_id"; }
  @Override public String roleCodeColumn()       { return "code"; }
  @Override public String parentChildColumn()    { return "child_role_id"; }
  @Override public String parentParentColumn()   { return "parent_role_id"; }
  @Override public String permissionCodeColumn() { return "perm_code"; }
  @Override public String principalIdColumn()   { return "user_id"; }
}
```

> **Note:** the bundled `JpaPermissionResolver` uses the default
> customizer's table names directly in its `@Query` SQL. To use a
> customizer, subclass `JpaPermissionResolver` and override the query
> strings to read from the customizer, or build your own resolver that
> delegates to `HrbacRoleRepository` with custom queries. The
> `HrbacSchemaCustomizer` SPI is provided as a stable contract for
> tools and future resolvers that consume it.

### Option C — skip the migration and write your own

If you want full control, do not depend on `hrbac-jpa`'s Flyway
migration. Instead:

1. Depend on `hrbac-core` only.
2. Implement `PermissionResolver` against your existing schema.
3. Use `DefaultAuthorizationEngine` directly or via the Spring Boot
   starter (which will pick up your `PermissionResolver` bean).

## Managing roles and assignments

The JPA adapter exposes `HrbacRoleRepository` (a Spring Data JPA
repository) and the JPA entities (`JpaRole`, `JpaRoleParent`,
`JpaRolePermission`, `JpaPrincipalRole`, `JpaPermission`). You can
inject these into your admin services to create roles, set parents,
grant permissions, and assign roles to principals.

Example admin service:

```java
@Service
public class RoleAdminService {

  private final HrbacRoleRepository roles;
  private final EffectivePermissionCache cache;

  public RoleAdminService(HrbacRoleRepository roles, EffectivePermissionCache cache) {
    this.roles = roles;
    this.cache = cache;
  }

  @Transactional
  public void assignRole(UUID principalId, UUID roleId) {
    roles.getEntityManager().persist(
        new JpaPrincipalRole(principalId, roleId));
    cache.invalidate(principalId);   // mandatory after mutation
  }

  @Transactional
  public void addParent(UUID childId, UUID parentId) {
    roles.getEntityManager().persist(
        new JpaRoleParent(childId, parentId));
    // invalidate all principals who have childId (or any descendant).
    // For simplicity, you may invalidate the whole cache:
    if (cache instanceof InMemoryEffectivePermissionCache imc) {
      imc.clear();
    }
  }
}
```

> The `getEntityManager()` snippet above is illustrative; in practice
> inject `EntityManager` directly or add a custom repository method.

## Cache invalidation after mutations

The cache is your responsibility. After any of the following, you must
invalidate affected principal entries (or clear the cache):

- Assign or revoke a role (`hrbac_principal_role` insert/delete)
- Add or remove a role parent (`hrbac_role_parent` insert/delete)
- Grant or revoke a permission on a role (`hrbac_role_permission`
  insert/delete)
- Modify a role's scope

If you skip invalidation, the cache will serve stale permissions until
the TTL expires (Redis) or the process restarts (in-memory).

## Database compatibility

The bundled migration and recursive CTE target **PostgreSQL 13+**. The
adapter has been integration-tested with PostgreSQL via Testcontainers.

For other databases:

- **MySQL 8+ / MariaDB 10.2+** — recursive CTEs are supported. You may
  need to adjust the `COALESCE` partial unique index (MySQL does not
  support partial indexes the same way).
- **Oracle** — recursive CTEs are supported via `WITH RECURSIVE` (Oracle
  11.2+). The `COALESCE` partial unique index needs rewriting.
- **H2** — supported in PostgreSQL compatibility mode for tests. Do
  not use H2 as a production database.

For non-PostgreSQL databases, copy the migration into your own
`db/migration` directory, adjust the SQL, and disable the bundled
migration.
