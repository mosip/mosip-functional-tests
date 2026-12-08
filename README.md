# MOSIP Functional Tests

The **`mosip-functional-tests`** repository contains the reusable **`apitest-commons`** library, which simplifies API testing with pre-built utilities and helpers. The **`apitest-commons`** can be used as a dependency in POM files for MOSIP testrigs of all the modules and can consume the reusable codes.

---

## Repository Structure

This repository consists of:
1. **`apitest-commons`**:
   - A reusable library for API testing.
   - Released independently to [Maven Central](https://search.maven.org/) under the artifact ID `apitest-commons`.
   - Includes its own [README](apitest-commons/README.md) for detailed instructions on setup and usage.
2. **`uitestrig-platform`**:
   - Parent POM for the shared UI automation framework (`uitest-commons`, plus optional
     `uitest-browserstack` and `uitest-ai`) — Playwright, Cucumber BDD, run via JUnit5 Platform Suite.
   - Consumed as a dependency by each MOSIP module's own UI testrig (e.g. `uitest-resident` in
     `mosip/resident-ui`).
   - Includes its own [README](uitestrig-platform/README.md) for detailed instructions on setup and usage.

---

## Prerequisites

To use this repository, ensure you have:
- **Java 21** ([download here](https://jdk.java.net/)).
- **Maven 3.9.6** or higher ([installation guide](https://maven.apache.org/install.html)).
- Access to necessary MOSIP services or mocked test environments.

---

## Apitest Commons

### Setting Up and Building the Project
- Refer to the ReadMe file [README](apitest-commons/README.md)

### Using it as dependency in the Project
- Add the following dependency in the POM of required project
    ```sh
    <dependency>
      <groupId>io.mosip.testrig.apitest.commons</groupId>
      <artifactId>apitest-commons</artifactId>
      <version>1.8.0-SNAPSHOT</version>
    </dependency>
    ```

---

## Versioning and Release

`apitest-commons` and `uitestrig-platform` live in this one repository but are **versioned and released independently**:

| Component | Version line | Git tag | Follows |
|---|---|---|---|
| `apitest-commons` | `1.8.0-SNAPSHOT` → `1.8.0` | `v1.8.0` | the MOSIP platform release train |
| `uitestrig-platform` (`uitest-commons`, `uitest-browserstack`, `uitest-ai`) | `1.0.0-SNAPSHOT` → `1.0.0` | `uitestrig-platform-v1.0.0` | its own [semantic version](https://semver.org/) |

POMs on every branch always carry `-SNAPSHOT` versions. DevOps sets the release version during release activity. The step-by-step checklist, release order and CI behaviour are in [docs/release-process.md](docs/release-process.md).

---

## License
This project is licensed under the terms of [Mozilla Public License 2.0](https://github.com/mosip/mosip-platform/blob/master/LICENSE)
