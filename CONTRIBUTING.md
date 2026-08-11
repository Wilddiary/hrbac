# Contributing to hrbac

Thanks for your interest in contributing! This project is experimental
and contributions — bug reports, fixes, features, docs — are welcome.

## Before you start

- The project targets **Java 21** and **Maven 3.9+**.
- The core module (`hrbac-core`) must remain free of Spring, JPA, and any
  framework coupling. Architecture tests enforce this — do not weaken
  them to make a build pass.
- Public API changes are breaking until 1.0. Open an issue to discuss
  API changes before opening a PR.

## Development setup

```bash
git clone https://github.com/wilddiary/hrbac.git
cd hrbac
./mvnw -ntp verify
```

Integration tests in `hrbac-jpa` use Testcontainers + PostgreSQL. Docker
must be available.

## Coding standards

- Constructor injection only. No field injection.
- No wildcard imports.
- No `@SuppressWarnings` without a justification comment.
- Public APIs require JavaDoc.
- One behavior per test. Use descriptive test names
  (`shouldReturnXWhenY`, not `testX`).
- Follow SOLID and the layer rules enforced by ArchUnit.

## Pull request checklist

- [ ] Branch is up to date with `main`
- [ ] `mvn -ntp verify` passes locally
- [ ] New public API has JavaDoc
- [ ] New behavior has unit tests
- [ ] No new `hrbac-core` dependency on Spring/JPA/Nexus types
- [ ] Commit messages are clear and atomic
- [ ] You have not committed secrets, keys, or credentials

## Signing off

By submitting a pull request, you certify that your contribution is your
own original work and that you have the right to license it under the
Apache License 2.0. This is the same convention used by the Linux kernel
[Developer Certificate of Origin](https://developercertificate.org/).

Add `Signed-off-by: Your Name <you@example.com>` to each commit, or use
`git commit -s`.

## Reporting security issues

See [SECURITY.md](SECURITY.md). Do not open public issues for security
reports.
