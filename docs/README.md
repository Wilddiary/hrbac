# Wild Diary HRBAC — Documentation

A generic, configurable, extensible **Hierarchical Role-Based Access
Control (HRBAC)** library for Java applications.

## Documentation index

| Document | Audience | When to read |
|---|---|---|
| [01 — Getting started](01-getting-started.md) | New adopters | First; 5-minute quickstart |
| [02 — Core concepts](02-core-concepts.md) | All | Understand the model before integrating |
| [03 — Installation](03-installation.md) | All | Maven/Gradle coordinates, BOM, module selection |
| [04 — Spring Boot starter](04-spring-boot-starter.md) | Spring Boot users | Auto-configuration, properties, cache selection |
| [05 — JPA adapter](05-jpa-adapter.md) | JPA users | Schema, Flyway, customizer, principal id mapping |
| [06 — Redis cache](06-redis-cache.md) | Multi-node deployments | Redis-backed effective-permission cache |
| [07 — Adoption scenarios](07-scenarios.md) | All | Worked examples for 10 common situations |
| [08 — Observability](08-observability.md) | Operators | Micrometer metrics, audit sink, tuning |
| [09 — Advanced topics](09-advanced-topics.md) | Power users | Custom engines, scope filtering, performance |
| [Releasing](../RELEASING.md) | Maintainers | Cutting a release to Maven Central |

## What is HRBAC?

**Hierarchical RBAC** extends standard role-based access control with
**role inheritance**: a role can inherit permissions from one or more
parent roles, transitively. A principal's effective permissions are the
union of all permissions granted to their assigned roles and to any
ancestor roles in the inheritance graph.

This lets you model permission graphs like:

```
VIEWER ──> EDITOR ──> MANAGER ──> ADMIN
  read     write     delete      everything
```

…without duplicating permission grants on every role. A `MANAGER`
automatically has `read` and `write` because `MANAGER` inherits from
`EDITOR`, which inherits from `VIEWER`.

## Why this library?

- **Framework-neutral core.** `hrbac-core` has zero Spring and zero JPA
  dependencies. Use it in any Java 21+ application.
- **Pluggable persistence.** Ship a JPA adapter with a neutral schema,
  or implement `PermissionResolver` against your existing schema.
- **Pluggable cache.** In-memory for single-node, Redis for multi-node,
  or your own implementation.
- **Pluggable observability.** Micrometer metrics and an audit sink
  are SPI-based; no-op defaults mean zero overhead when disabled.
- **Resource-level authorization.** A separate `ResourceAuthorizationPolicy<T>`
  SPI lets you compose permission checks with resource-level checks
  (e.g., "is this document owned by the principal?") without coupling
  the engine to your domain.
- **Open source.** Apache 2.0 licensed.

## Quick navigation

- **"I just want to try it"** → [01 — Getting started](01-getting-started.md)
- **"I'm using Spring Boot"** → [04 — Spring Boot starter](04-spring-boot-starter.md)
- **"I have an existing schema"** → [05 — JPA adapter → Schema customizer](05-jpa-adapter.md#customizing-the-schema)
- **"Show me real examples"** → [07 — Adoption scenarios](07-scenarios.md)
- **"How do I observe it in production"** → [08 — Observability](08-observability.md)

## License

Apache License 2.0. See [LICENSE](../LICENSE) and [NOTICE](../NOTICE).
