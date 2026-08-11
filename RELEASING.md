# Releasing hrbac

This document describes how to cut a release and publish it to
[Maven Central](https://central.sonatype.com/) via the
Sonatype Central Portal.

## Prerequisites (one-time setup)

### 1. Sonatype Central Portal account

1. Sign in at <https://central.sonatype.com/> (uses Sonatype JIRA or GitHub
   OAuth).
2. Verify your namespace `com.wilddiary` is registered and your account is
   authorized to publish under it. For a new namespace, follow the Sonatype
   onboarding flow.
3. Generate a portal token: Profile → Access Token. Record the username
   and token (the token is shown once).

### 2. Maven settings

Add the portal credentials to `~/.m2/settings.xml`:

```xml
<settings>
  <servers>
    <server>
      <id>central</id>
      <username>YOUR_PORTAL_USERNAME</username>
      <password>YOUR_PORTAL_TOKEN</password>
    </server>
  </servers>
</settings>
```

The `id` must match the `publishingServerId` in the `central-publishing-maven-plugin`
configuration in `pom.xml`.

### 3. GPG key for signing

Maven Central requires all artifacts to be GPG-signed with a key published
to a public keyserver.

```bash
# Generate a key (if you don't have one)
gpg --full-generate-key
# Use RSA 4096, 2y expiry, your name, your email

# List keys
gpg --list-secret-keys --keyid-format=long

# Publish to a keyserver
gpg --keyserver keys.openpgp.org --send-keys YOUR_KEY_ID
# Also publish to ubuntu and mit for redundancy
gpg --keyserver keyserver.ubuntu.com --send-keys YOUR_KEY_ID
```

Configure Maven to use the key. Add to `~/.m2/settings.xml` under
`<profiles><profile><id>release</id>`:

```xml
<properties>
  <gpg.keyname>YOUR_KEY_ID</gpg.keyname>
</properties>
```

Or pass `-Dgpg.keyname=YOUR_KEY_ID` on the command line.

## Cutting a release

### 1. Prepare the release version

```bash
mvn -B -ntp versions:set -DnewVersion=0.1.0 -DgenerateBackupPoms=false
```

This updates `<version>` in all module poms. Verify with `git diff`.

### 2. Commit the version bump

```bash
git commit -am "Release 0.1.0"
```

### 3. Build and verify

```bash
./mvnw -B -ntp -Ddependency-check.skip=false clean verify
```

This runs Spotless, Checkstyle, SpotBugs, OWASP dependency-check (when not
skipped), unit tests, and integration tests. All must pass.

### 4. Deploy to Sonatype Central Portal

```bash
mvn -B -ntp -Prelease clean deploy -DskipTests
```

The `release` profile wires:
- `central-publishing-maven-plugin` — uploads to the Central Portal and
  auto-publishes.
- `maven-gpg-plugin` — signs all artifacts.
- `maven-source-plugin` and `maven-javadoc-plugin` — attach sources and
  javadoc jars (already bound in each module).

The plugin waits until the bundle is published (`waitUntil=published`).
This can take 10–30 minutes for the first release of a new version.

### 5. Tag the release

```bash
git tag -s v0.1.0 -m "Release 0.1.0"
git push origin v0.1.0
```

### 6. Bump to the next snapshot

```bash
mvn -B -ntp versions:set -DnewVersion=0.2.0-SNAPSHOT -DgenerateBackupPoms=false
git commit -am "Start 0.2.0-SNAPSHOT"
git push
```

## Verifying the release

After the portal marks the bundle as published, the artifacts appear on
Maven Central within ~30 minutes:

```bash
# Check the portal UI
open https://central.sonatype.com/artifact/com.wilddiary.hrbac/hrbac-parent/0.1.0

# Verify on Maven Central
curl -s "https://repo1.maven.org/maven2/com/wilddiary/hrbac/hrbac-parent/0.1.0/" | head
```

## GitHub Actions workflows

This project uses the shared [Wilddiary/workflows](https://github.com/Wilddiary/workflows)
reusable workflows, matching [spring-base-starter](https://github.com/Wilddiary/spring-base-starter).

| Workflow | File | When it runs |
|---|---|---|
| **Build** | `.github/workflows/maven-build.yml` | PRs and non-`main` pushes (fast verify, OWASP skipped) |
| **Release** | `.github/workflows/maven-release.yml` | Push to `main` when `pom.xml` or `**/src/**` changes |
| **Dependency check** | `.github/workflows/maven-dependency-check.yml` | Weekly (Monday 06:00 UTC) and manual dispatch |
| **CodeQL** | `.github/workflows/codeql.yml` | Push/PR to `main`, weekly schedule |

### Automated release (recommended)

On every qualifying push to `main`, the **Release** workflow runs:

```text
mvn release:clean release:prepare release:perform
```

This will:

1. Strip `-SNAPSHOT` from the current version (e.g. `0.1.0-SNAPSHOT` → `0.1.0`)
2. Create a signed Git tag (e.g. `v0.1.0`)
3. Deploy signed artifacts to Maven Central via the Central Portal
4. Bump to the next snapshot (e.g. `0.1.1-SNAPSHOT`) and push back to `main`

### Required repository secrets

Configure at **Settings → Secrets and variables → Actions** on
`Wilddiary/hrbac`:

| Secret | Purpose |
|---|---|
| `GPG_PRIVATE_KEY` | ASCII-armored GPG private key for signing artifacts |
| `GPG_PASS_PHRASE` | Passphrase for the GPG key |
| `DEPLOY_PRIVATE_KEY` | SSH private key with write access to push release commits/tags |
| `CENTRAL_USERNAME` | Sonatype Central Portal username |
| `CENTRAL_TOKEN` | Sonatype Central Portal token |
| `NVD_API_KEY` | NVD API key for OWASP dependency-check (weekly scan) |

The release workflow imports the GPG key, configures Maven Central
credentials (`server-id: central`), and uses `DEPLOY_PRIVATE_KEY` to push
the version-bump commits and tags created by `maven-release-plugin`.

### Manual release (local)

You can still release locally without CI:

```bash
./mvnw -B -ntp release:clean release:prepare release:perform \
  -Ddependency-check.skip=true
```

Requires `~/.m2/settings.xml` with a `central` server entry and a GPG key
configured locally.

## Rollback

If a release is broken and not yet published on the portal, you can drop
the bundle via the Central Portal UI. Once published to Maven Central,
artifacts are immutable and cannot be removed — you must publish a new
version with the fix.

## Notes

- The `release` profile is activated by `maven-release-plugin` during
  `release:perform`. For manual deploys, pass `-Prelease`.
- OWASP dependency-check is **skipped by default** (`dependency-check.skip=true`).
  Run `./mvnw verify -Ddependency-check.skip=false` locally, or use the weekly
  **Dependency check** workflow in GitHub Actions.
- Snapshot deployments (`0.x.0-SNAPSHOT`) go to
  `https://central.sonatype.com/repository/maven-snapshots/` and do not
  require GPG signing.
