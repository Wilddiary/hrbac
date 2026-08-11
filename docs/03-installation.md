# 03 — Installation

## Modules

| Module | Coordinates | Purpose | Depends on |
|---|---|---|---|
| `hrbac-core` | `com.wilddiary.hrbac:hrbac-core` | Engine, SPIs, in-memory cache, no-op metrics/audit | nothing |
| `hrbac-jpa` | `com.wilddiary.hrbac:hrbac-jpa` | JPA adapter: neutral schema, Flyway migration, recursive-CTE resolver | `hrbac-core`, Spring Data JPA, Flyway |
| `hrbac-redis` | `com.wilddiary.hrbac:hrbac-redis` | Redis-backed `EffectivePermissionCache` | `hrbac-core`, Spring Data Redis |
| `hrbac-spring-boot-starter` | `com.wilddiary.hrbac:hrbac-spring-boot-starter` | Auto-configuration for Spring Boot apps | `hrbac-core`, optional `hrbac-jpa`, optional `hrbac-redis` |

`hrbac-parent` is the BOM / parent POM. Import it in
`<dependencyManagement>` to align versions across modules.

## Choose your modules

| Your situation | Modules |
|---|---|
| Plain Java, no Spring, no JPA | `hrbac-core` |
| Spring Boot, JPA, PostgreSQL, single node | `hrbac-core`, `hrbac-jpa`, `hrbac-spring-boot-starter` |
| Spring Boot, JPA, PostgreSQL, multi-node | above + `hrbac-redis` |
| Spring Boot, custom resolver (e.g., existing schema) | `hrbac-core`, `hrbac-spring-boot-starter` |
| Non-Spring framework (Quarkus, Helidon, plain Java + JPA) | `hrbac-core`, `hrbac-jpa` |

## Java version

Java 21 or later. The library uses `Set.copyOf`, `Optional.orElseGet`,
records, and sealed interfaces where appropriate.

## Maven

### With the BOM (recommended)

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>com.wilddiary.hrbac</groupId>
      <artifactId>hrbac-parent</artifactId>
      <version>0.1.0</version>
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
  <dependency>
    <groupId>com.wilddiary.hrbac</groupId>
    <artifactId>hrbac-jpa</artifactId>
  </dependency>
  <dependency>
    <groupId>com.wilddiary.hrbac</groupId>
    <artifactId>hrbac-spring-boot-starter</artifactId>
  </dependency>
</dependencies>
```

### Without the BOM

```xml
<dependencies>
  <dependency>
    <groupId>com.wilddiary.hrbac</groupId>
    <artifactId>hrbac-core</artifactId>
    <version>0.1.0</version>
  </dependency>
</dependencies>
```

## Gradle

### Kotlin DSL

```kotlin
dependencies {
    implementation(platform("com.wilddiary.hrbac:hrbac-parent:0.1.0"))
    implementation("com.wilddiary.hrbac:hrbac-core")
    implementation("com.wilddiary.hrbac:hrbac-jpa")
    implementation("com.wilddiary.hrbac:hrbac-spring-boot-starter")
}
```

### Groovy DSL

```groovy
dependencies {
    implementation platform("com.wilddiary.hrbac:hrbac-parent:0.1.0")
    implementation "com.wilddiary.hrbac:hrbac-core"
    implementation "com.wilddiary.hrbac:hrbac-jpa"
    implementation "com.wilddiary.hrbac:hrbac-spring-boot-starter"
}
```

## Snapshots

Snapshot versions (e.g., `0.1.0-SNAPSHOT`) are published to the Sonatype
Snapshots repository. Add it to your build if you want to track
in-development versions.

### Maven

```xml
<repositories>
  <repository>
    <id>sonatype-snapshots</id>
    <url>https://central.sonatype.com/repository/maven-snapshots/</url>
    <releases><enabled>false</enabled></releases>
    <snapshots><enabled>true</enabled></snapshots>
  </repository>
</repositories>
```

### Gradle

```kotlin
repositories {
    mavenCentral()
    maven {
        url = uri("https://central.sonatype.com/repository/maven-snapshots/")
    }
}
```

## Transitive dependencies

`hrbac-core` has **zero** transitive dependencies beyond the Java SE
standard library.

`hrbac-jpa` pulls in:

- `jakarta.persistence-api`
- `jakarta.annotation-api`
- `spring-data-jpa`
- `hibernate-core`
- `flyway-core` and `flyway-database-postgresql`

`hrbac-redis` pulls in `spring-data-redis`.

`hrbac-spring-boot-starter` pulls in `spring-boot-autoconfigure`. Its
optional dependencies (`hrbac-jpa`, `hrbac-redis`,
`spring-data-redis`, `micrometer-core`) are wired only when present on
your classpath.

## Verifying the installation

After adding the dependency, this should compile and run:

```java
import com.wilddiary.hrbac.AuthorizationEngine;
import com.wilddiary.hrbac.DefaultAuthorizationEngine;
import com.wilddiary.hrbac.NoopAuthorizationAuditSink;
import com.wilddiary.hrbac.NoopHrbacMetrics;
import com.wilddiary.hrbac.PermissionResolver;

import java.time.Duration;
import java.util.Set;

public class SmokeTest {
  public static void main(String[] args) {
    PermissionResolver resolver = p -> Set.of("hello:world");
    var engine = new DefaultAuthorizationEngine(
        resolver,
        null,                            // no cache
        NoopHrbacMetrics.INSTANCE,
        NoopAuthorizationAuditSink.INSTANCE,
        Duration.ZERO);

    boolean ok = engine.has(() -> "alice", "hello:world");
    System.out.println(ok ? "OK" : "FAIL");
  }
}
```

If this prints `OK`, your installation is correct.
