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
      <id>central-portal</id>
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
mvn -B -ntp -Pci clean verify
```

This runs Spotless, Checkstyle, SpotBugs, OWASP dependency-check, unit
tests, and integration tests. All must pass.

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

## GitHub Actions release workflow

`.github/workflows/release.yml` automates the publish step. It triggers on:
- GitHub Release published (manual, via the Releases UI)
- `workflow_dispatch` with a `release-version` input

Required repository secrets (Settings → Secrets and variables → Actions):

| Secret | Purpose |
|---|---|
| `CENTRAL_PORTAL_TOKEN` | Sonatype Central Portal username |
| `CENTRAL_PORTAL_TOKEN_PASSWORD` | Sonatype Central Portal token |
| `GPG_PRIVATE_KEY` | ASCII-armored GPG private key |
| `GPG_PASSPHRASE` | Passphrase for the GPG key |

The workflow:
1. Checks out the repo
2. Imports the GPG key
3. Sets the release version (if `workflow_dispatch`)
4. Runs `mvn -Prelease clean deploy -DskipTests`

## Rollback

If a release is broken and not yet published on the portal, you can drop
the bundle via the Central Portal UI. Once published to Maven Central,
artifacts are immutable and cannot be removed — you must publish a new
version with the fix.

## Notes

- The `release` profile is **not** active by default. Always pass
  `-Prelease` when deploying.
- The `ci` profile runs OWASP dependency-check; it is active in CI but
  not in local builds unless `-Pci` is passed.
- Snapshot deployments (`0.x.0-SNAPSHOT`) go to
  `https://central.sonatype.com/repository/maven-snapshots/` and do not
  require GPG signing.
