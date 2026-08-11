# hrbac

[![Build](https://github.com/Wilddiary/hrbac/actions/workflows/maven-build.yml/badge.svg)](https://github.com/Wilddiary/hrbac/actions/workflows/maven-build.yml)
[![Release](https://github.com/Wilddiary/hrbac/actions/workflows/maven-release.yml/badge.svg)](https://github.com/Wilddiary/hrbac/actions/workflows/maven-release.yml)
[![Dependency check](https://github.com/Wilddiary/hrbac/actions/workflows/maven-dependency-check.yml/badge.svg)](https://github.com/Wilddiary/hrbac/actions/workflows/maven-dependency-check.yml)
[![CodeQL](https://github.com/Wilddiary/hrbac/actions/workflows/codeql.yml/badge.svg)](https://github.com/Wilddiary/hrbac/actions/workflows/codeql.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.wilddiary.hrbac/hrbac-parent.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/com.wilddiary.hrbac/hrbac-parent)
[![Sonatype Snapshots](https://img.shields.io/nexus/s/com.wilddiary.hrbac/hrbac-parent?server=https%3A%2F%2Fcentral.sonatype.com&label=Sonatype%20Snapshots)](https://central.sonatype.com/repository/maven-snapshots/)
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

## Documentation

Complete user documentation lives in [`docs/`](docs/README.md). Start there:

- [01 — Getting started](docs/01-getting-started.md) — 5-minute quickstart
- [02 — Core concepts](docs/02-core-concepts.md) — the mental model
- [03 — Installation](docs/03-installation.md) — Maven/Gradle coordinates, module selection
- [04 — Spring Boot starter](docs/04-spring-boot-starter.md) — auto-configuration
- [05 — JPA adapter](docs/05-jpa-adapter.md) — schema, Flyway, customizer
- [06 — Redis cache](docs/06-redis-cache.md) — multi-node cache
- [07 — Adoption scenarios](docs/07-scenarios.md) — 10 worked examples
- [08 — Observability](docs/08-observability.md) — metrics, audit, health
- [09 — Advanced topics](docs/09-advanced-topics.md) — custom engines, scope filtering, performance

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
AuthorizationEngine engine = new DefaultAuthorizationEngine(resolver);

Principal principal = () -> "alice";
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

The default schema is intentionally neutral — no tenant, organization, or
domain-specific concepts are baked in. Adopters supply their own principal
table; `hrbac_principal_role.principal_id` has no FK by default so it can
reference any principal table.

See `hrbac-jpa/src/main/resources/db/migration/V1__hrbac_schema.sql`.

A `HrbacSchemaCustomizer` SPI lets adopters rename tables/columns or point
the resolver at an existing schema without modifying the library.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Pull requests require the CI build
to pass (compile, unit tests, ArchUnit layer rules, Spotless, Checkstyle,
SpotBugs, OWASP dependency check).

## Releasing

Releases are published to [Sonatype Central Portal](https://central.sonatype.com/)
and synced to Maven Central automatically via GitHub Actions on push to `main`.

See [RELEASING.md](RELEASING.md) for prerequisites, required secrets, and
manual release steps.

### Required GitHub secrets

| Secret | Purpose |
|---|---|
| `GPG_PRIVATE_KEY` | GPG private key for signing artifacts |
| `GPG_PASS_PHRASE` | GPG key passphrase |
| `DEPLOY_PRIVATE_KEY` | SSH key to push release commits/tags |
| `CENTRAL_USERNAME` | Sonatype Central Portal username |
| `CENTRAL_TOKEN` | Sonatype Central Portal token |
| `NVD_API_KEY` | NVD API key (weekly OWASP scan) |

## Security

To report a security vulnerability, see [SECURITY.md](SECURITY.md). Please
do **not** open a public issue for security reports.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
