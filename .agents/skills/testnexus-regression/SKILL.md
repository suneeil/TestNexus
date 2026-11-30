---
name: testnexus-regression
description: Select, execute, and verify relevant Maven/JUnit 5 regression tests in the TestNexus Java 21 repository, including REST, gRPC, shared utilities, and Playwright when present. Use when asked to run tests, validate a change, check regressions, or assess test readiness.
---

# TestNexus Regression

## Goal
Select the smallest defensible verification scope, execute approved checks, and report reproducible evidence without concealing failures. TestNexus is a reusable library consumed by other projects; prioritize compatibility.

## Repository context
- Read the root `../../../AGENTS.md` first; it takes precedence for repository-specific approval rules.
- Inspect the actual `../../../pom.xml`, Maven profiles, module list, test tags, and CI workflows. Do not assume the proposed Playwright module exists.
- Existing documented commands (verify them against the current POM):
  - `mvn clean verify` — default unit tests.
  - `mvn clean verify -Prest-tests` — REST-tagged tests and configured Allure reporting.
  - `mvn clean verify -Pgrpc-tests` — gRPC-tagged tests and configured Allure reporting.
- Look for `../../../README.md`, `../../../JAR_BUILD.md`, and relevant documentation when needed.

## Approval boundary
- Repository is read-only by default. Reading files and non-mutating diagnostics are allowed.
- Maven build/test commands normally create or delete files in `../../../target` or report directories; **describe the command, expected file effects, scope, and obtain explicit approval before running**. `mvn clean` deletes generated output and needs approval.
- Never edit code, tests, POMs, configs, snapshots, baselines, or CI files without separate explicit approval.
- Do not run Docker services, publish artifacts, deploy, or access live environments without approval and configuration review.
- If the user requests a dry run or has not approved execution, provide a test plan only.

## Workflow

### 1. Discover
1. Read `../../../AGENTS.md` and inspect the actual project structure.
2. Identify changed files using available git diff/status information; if no diff is present, use the user's requested feature or module.
3. Map changes to affected packages, Maven modules, tests, consumer-facing APIs, and configurations.
4. Inspect test tags and Maven profiles; do not assume `rest` or `grpc` profile semantics beyond the POM.
5. Determine whether integration tests require reachable services, credentials, Docker, or other prerequisites. Do not print secrets.

### 2. Propose verification
Explain the proposed commands, why each is needed, estimated scope, environmental dependencies, and generated/deleted outputs. Request approval before executing commands that write files. Prefer targeted tests first, followed by broader checks when justified.

Suggested decision matrix (validate before using):

| Change | Minimum checks | Broader checks |
| --- | --- | --- |
| Common/report/io/async utility | Related unit tests | `mvn clean verify`; REST/gRPC if affected |
| REST behavior | Relevant REST tests | `mvn clean verify -Prest-tests` |
| gRPC behavior | Relevant gRPC tests | `mvn clean verify -Pgrpc-tests` |
| Shared dependencies or public API | Default tests and relevant tagged suites | Both REST and gRPC; consumer compatibility where available |
| Playwright (if implemented) | Playwright module tests | Parallel execution and Allure artifact-isolation checks |
| Documentation only | Links and command validation | Build only if examples/config changed |

### 3. Execute approved checks
1. Record command, working directory, relevant profile, and environment (without secrets).
2. Run approved commands; capture exit codes and identify Maven/Surefire/Failsafe report locations from actual configuration.
3. Do not assume an Allure HTML report is generated merely because `allure-results` exists; distinguish raw results from HTML generation.
4. When multiple suites run, preserve result provenance and do not merge artifacts in a way that overwrites other tests.
5. For Playwright parallel tests, verify each test has isolated browser context and correctly associated evidence; do not treat a single passing run as proof of race-free behavior.

### 4. Evaluate
- Compare observed outcomes with requested acceptance criteria.
- Count passed, failed, skipped, and aborted tests using authoritative test-runner output; avoid double-counting retries or aggregated suites.
- Distinguish build failures, test assertion failures, environment failures, and missing prerequisites.
- Never mark unexecuted tests as passed.
- If tests fail, invoke the `testnexus-failure-analysis` workflow when available, or recommend it. Do not automatically change files.

### 5. Report
Provide:
- Change/feature under test and affected modules.
- Commands proposed, approved, and executed.
- Per-command exit status and test totals.
- Relevant report paths and whether Allure HTML was generated.
- Regression conclusion: **PASS**, **FAIL**, or **INCOMPLETE**, with scope.
- Unexecuted checks, blockers, risks, and recommended next action.

## Guardrails
- Never alter or weaken assertions, disable tests, add arbitrary sleeps, or introduce retries to make a build green.
- Never leak access tokens, credentials, private request bodies, or sensitive test data into summaries or reports.
- Do not silently change the scope of the verification plan; ask approval when expansion creates files or executes additional tests.
- Do not claim consumer compatibility is verified unless consumer tests or compatibility checks actually ran.
