# hrbac

[![CI](https://github.com/wilddiary/hrbac/actions/workflows/ci.yml/badge.svg)](https://github.com/wilddiary/hrbac/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)
[![Java](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://openjdk.org/projects/jdk/21/)

> **Status: experimental** — APIs are not yet stable. Expect breaking changes until 1.0.

A generic, configurable, extensible **Hierarchical Role-Based Access Control
(HRBAC)** library for Java applications.

Roles inherit permissions from parent roles transitively. Permission
resolution is pluggable. Caching, metrics, and audit are SPI-based. The
core module has zero Spring and zero JPA dependencies, so it can be used
in any Java 21+ application.

## Modules

| Module | Purpose |
|---|---|
| `hrbac-core` | Pure Java interfaces, `DefaultAuthorizationEngine`, in-memory cache, no-op metrics/audit. Zero Spring/JPA. |
| `hrbac-jpa` | JPA adapter with a neutral schema (`hrbac_role`, `hrbac_role_parent`, `hrbac_permission`, `hrbac_role_permission`, `hrbac_principal_role`) and a recursive CTE permission resolver. |
| `hrbac-redis` | Redis-backed `EffectivePermissionCache` (Jackson serialization). |
| `hrbac-spring-boot-starter` | Spring Boot 3.x auto-configuration wiring the engine, cache, metrics, and audit beans. |

## Quickstart

### Maven

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>com.wilddiary.hrbac</groupId>
      <artifactId>hrbac-parent</artifactId>
      <version>0.1.0-SNAPSHOT</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependency>
  <groupId>com.wilddiary.hrbac</groupId>
  <artifactId>hrbac-spring-boot-starter</artifactId>
</dependency>
```

### Core only (no Spring)

```java
PermissionResolver resolver = ...;              // your implementation
EffectivePermissionCache cache = new InMemoryEffectivePermissionCache();
AuthorizationEngine engine = new DefaultAuthorizationEngine(
    resolver, cache, NoopHrbacMetrics.INSTANCE, NoopAuthorizationAuditSink.INSTANCE);

Principal principal = () /* your principal */ ;
engine.require(principal, "document:read");     // throws PermissionDeniedException
boolean ok = engine.has(principal, "document:write");
```

## Concepts

- **Principal** — the actor (user, service account). Identified by an
  opaque `Object` id so the library does not impose a principal storage
  model.
- **Role** — a named bundle of permissions, optionally scoped to a
  scope id (e.g., an organization or tenant). Roles inherit permissions
  from parent roles transitively.
- **Permission** — a fine-grained code (e.g., `document:read`).
- **PermissionResolver** — produces the effective set of permission
  codes for a principal (after parent-role inheritance).
- **AuthorizationEngine** — `has(...)` / `require(...)` API on top of the
  resolver, with optional scope filtering.
- **ResourceAuthorizationPolicy<T>** — optional second layer for
  resource-level checks (e.g., "is this tenant in the principal's arc?").
- **EffectivePermissionCache** — pluggable cache (in-memory or Redis).
- **HrbacMetrics** / **AuthorizationAuditSink** — optional observability
  hooks.

## Schema (hrbac-jpa)

The default schema is intentionally neutral — no MSSP, tenant, or
organization concepts are baked in. Adopters supply their own principal
table; `hrbac_principal_role.principal_id` has no FK by default so it can
reference any principal table.

See `hrbac-jpa/src/main/resources/db/migration/V1__hrbac_schema.sql`.

A `HrbacSchemaCustomizer` SPI lets adopters rename tables/columns or point
the resolver at an existing schema without modifying the library.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Pull requests require the CI build
to pass (compile, unit tests, ArchUnit layer rules, OWASP dependency check).

## Security

To report a security vulnerability, see [SECURITY.md](SECURITY.md). Please
do **not** open a public issue for security reports.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
