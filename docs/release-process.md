# Release process: apitest-commons and uitestrig-platform

This repository publishes two independent sets of artifacts to Maven Central:

| Component | Artifacts (groupId:artifactId) | Version line | Git tag |
|---|---|---|---|
| `apitest-commons` | `io.mosip.testrig.apitest.commons:apitest-commons` | follows the MOSIP release train (1.8.0, 1.9.0, …) | `v<version>`, e.g. `v1.8.0` |
| `uitestrig-platform` | `io.mosip.testrig.uitestrig:uitestrig-platform` (parent POM), `uitest-commons`, `uitest-browserstack`, `uitest-ai` | own semantic version (1.0.0, 1.1.0, …) | `uitestrig-platform-v<version>`, e.g. `uitestrig-platform-v1.0.0` |

They are built separately. `uitestrig-platform` is **not** a module of the root `pom.xml`, and must
not be added to it, or the two would be forced onto one version.

`uitest-commons` depends on `apitest-commons` (the `apitest.commons.version` property in
`uitestrig-platform/pom.xml`), so `apitest-commons` is always released first.

## Version rules

- POMs on every branch carry **`-SNAPSHOT`** versions (`1.8.0-SNAPSHOT`, `1.0.0-SNAPSHOT`).
  Developers never commit a release version. DevOps sets it during release activity.
- Released versions are immutable on Maven Central. A fix needs a new version.
- `uitestrig-platform`: patch for fixes, minor for backward-compatible additions, major for
  breaking changes. All four of its artifacts always share one version.
- A release build must not depend on any `-SNAPSHOT`. `maven-enforcer-plugin`
  (`requireReleaseDeps`, only active when the project version is a release) fails the build if it does.

## Where the version lives

### apitest-commons

| File | Element | Snapshot | Release |
|---|---|---|---|
| `apitest-commons/pom.xml` | `project/version` | `1.8.0-SNAPSHOT` | `1.8.0` |
| `pom.xml` (repository root) | `project/version` | `1.8.0-SNAPSHOT` | `1.8.0` |
| `sonar/pom.xml` | `properties/sonar.projectVersion` | `1.8.0-SNAPSHOT` | `1.8.0` |

The jar-with-dependencies name (`fileName`) is derived from `project.version`, so it needs no edit.

### uitestrig-platform

Every one of these must change together:

| File | Element | Snapshot | Release |
|---|---|---|---|
| `uitestrig-platform/pom.xml` | `project/version` | `1.0.0-SNAPSHOT` | `1.0.0` |
| `uitestrig-platform/pom.xml` | `properties/apitest.commons.version` | `1.8.0-SNAPSHOT` | `1.8.0` (the released apitest-commons) |
| `uitestrig-platform/uitest-commons/pom.xml` | `parent/version` and `project/version` | `1.0.0-SNAPSHOT` | `1.0.0` |
| `uitestrig-platform/uitest-browserstack/pom.xml` | `parent/version` and `project/version` | `1.0.0-SNAPSHOT` | `1.0.0` |
| `uitestrig-platform/uitest-ai/pom.xml` | `parent/version` and `project/version` | `1.0.0-SNAPSHOT` | `1.0.0` |

The child POMs repeat their version on purpose: the shared `mosip/kattu` CI version check reads
`project/version` without resolving inheritance. The simplest way to change all of them at once:

```sh
cd uitestrig-platform
mvn versions:set -DnewVersion=1.0.0 -DgenerateBackupPoms=false
mvn versions:set-property -Dproperty=apitest.commons.version -DnewVersion=1.8.0 -DgenerateBackupPoms=false
```

## Release checklist

1. **apitest-commons**
   1. On the release branch (e.g. `release-1.8.x`), set the versions shown above to `1.8.0`.
   2. Publish it through CI. A manual run of *Automationtests Build* with `component = apitest-commons`
      builds and publishes only apitest-commons.
   3. Confirm `apitest-commons:1.8.0` is published on Maven Central (the Central publisher uses
      `autoPublish=false`, so the deployment must be published in the Central portal).
   4. Tag `v1.8.0` and create the GitHub release.
2. **uitestrig-platform** (only after step 1 is on Maven Central)
   1. Set its versions to `1.0.0` and `apitest.commons.version` to `1.8.0` (table above).
   2. Run *Automationtests Build* with `component = uitestrig-platform`.
   3. Confirm the parent POM **and** the three jars (each with `-sources` and `-javadoc` jars) are on
      Maven Central. Consumers cannot resolve `uitest-commons` without the parent POM.
   4. Tag `uitestrig-platform-v1.0.0` and create the GitHub release.
3. **Open the next development line** on the release branch: patch snapshots
   (`1.8.1-SNAPSHOT`, `1.0.1-SNAPSHOT`, `apitest.commons.version` and `sonar.projectVersion` → `1.8.1-SNAPSHOT`). On `develop`, use
   the next minor (`1.9.0-SNAPSHOT`, `1.1.0-SNAPSHOT`).

Either component can be patched on the release branch without releasing the other.

## Local builds

Copy the repository's [`settings.xml`](../settings.xml) into `~/.m2`. Its default profile adds the
Maven Central snapshots repository, so `-SNAPSHOT` builds of `apitest-commons` and `uitest-commons`
resolve in projects that consume them.

## CI behaviour (`.github/workflows/apitest-push-trigger.yml`)

| Trigger | apitest-commons jobs | uitestrig-platform jobs |
|---|---|---|
| push / pull request | run | run |
| manual run, `component = all` (default) | run | run |
| manual run, `component = apitest-commons` | run | skipped |
| manual run, `component = uitestrig-platform` | skipped | run |
| GitHub release | run (build and Sonar only) | run (build and Sonar only) |

Sonar is the exception: a single `sonar_analysis` job scans both components into one SonarCloud
project through `sonar/pom.xml`. It runs on every trigger except pull requests, whichever component is
selected. `sonar/pom.xml` is never published, so its own `project/version` never changes. Its
`sonar.projectVersion` is the version SonarCloud shows and follows the apitest-commons version.

Publishing to Central happens in the `publish_to_nexus*` jobs, which run on push and manual runs
(not on pull requests, `master` or release events). **After a component's release version is on
Central, a push to that branch would try to publish the same release version again and fail.**
Move the branch back to a `-SNAPSHOT` (checklist step 3) straight after releasing, or run the
workflow manually with the other component only.
