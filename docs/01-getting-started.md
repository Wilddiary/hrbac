# 01 — Getting started

This guide takes you from zero to a working HRBAC integration in about
five minutes. You'll define a resolver, build the engine, and check
permissions.

## Prerequisites

- Java 21 or later
- Maven 3.9+ or Gradle 8+
- (For the JPA adapter) a PostgreSQL 13+ database

## Step 1 — Add the dependency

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

<dependencies>
  <dependency>
    <groupId>com.wilddiary.hrbac</groupId>
    <artifactId>hrbac-core</artifactId>
  </dependency>
</dependencies>
```

### Gradle

```kotlin
dependencies {
    implementation(platform("com.wilddiary.hrbac:hrbac-parent:0.1.0-SNAPSHOT"))
    implementation("com.wilddiary.hrbac:hrbac-core")
}
```

> Snapshot versions are published to the
> [Sonatype Snapshots repository](https://central.sonatype.com/repository/maven-snapshots/).
> Once `0.1.0` is released, use that instead of `0.1.0-SNAPSHOT`.

## Step 2 — Implement a PermissionResolver

The resolver is the only thing the engine needs to know about your
storage. For this quickstart, we'll use an in-memory resolver backed by a
`Map`.

```java
package com.example.myapp;

import com.wilddiary.hrbac.PermissionResolver;
import com.wilddiary.hrbac.Principal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class InMemoryPermissionResolver implements PermissionResolver {

  private final Map<Object, Set<String>> store = new HashMap<>();

  public void grant(Object principalId, String permission) {
    store.computeIfAbsent(principalId, k -> new HashSet<>()).add(permission);
  }

  @Override
  public Set<String> effectivePermissions(Principal principal) {
    return Set.copyOf(store.getOrDefault(principal.getId(), Set.of()));
  }

  @Override
  public Set<String> effectivePermissionsInScope(Principal principal, Object scopeId) {
    return effectivePermissions(principal);
  }
}
```

## Step 3 — Build the engine

The default engine has a single-arg constructor (no caching, no metrics,
no audit) and a five-arg constructor for full control.

```java
package com.example.myapp;

import com.wilddiary.hrbac.AuthorizationEngine;
import com.wilddiary.hrbac.DefaultAuthorizationEngine;
import com.wilddiary.hrbac.PermissionDeniedException;
import com.wilddiary.hrbac.Principal;

public final class MyAuthorizer {

  private final AuthorizationEngine engine;

  public MyAuthorizer() {
    InMemoryPermissionResolver resolver = new InMemoryPermissionResolver();
    resolver.grant("alice", "document:read");
    resolver.grant("alice", "document:write");
    resolver.grant("bob", "document:read");
    this.engine = new DefaultAuthorizationEngine(resolver);
  }

  public boolean canRead(String userId) {
    return engine.has(() -> userId, "document:read");
  }

  public void requireWrite(String userId) {
    Principal principal = () -> userId;
    engine.require(principal, "document:write"); // throws if denied
  }
}
```

## Step 4 — Check permissions

```java
MyAuthorizer authz = new MyAuthorizer();

// Bob can read
assert authz.canRead("bob");                 // true

// Bob cannot write
try {
  authz.requireWrite("bob");
  throw new AssertionError("should have been denied");
} catch (PermissionDeniedException e) {
  // expected
}

// Alice can write
authz.requireWrite("alice"); // no exception
```

## Where to go next

- [02 — Core concepts](02-core-concepts.md) — understand `Principal`,
  `Role`, `Permission`, and the engine contract.
- [04 — Spring Boot starter](04-spring-boot-starter.md) — let Spring
  wire the engine for you.
- [07 — Adoption scenarios](07-scenarios.md) — worked examples for
  hierarchical roles, multi-tenant apps, and more.
