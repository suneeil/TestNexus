---
name: testnexus-regression
description: Select, execute, and verify relevant Maven/JUnit 5 regression tests in TestNexus and consumer projects, including REST, gRPC, shared utilities, and Playwright when present. Use when asked to run tests, validate a change, check regressions, or assess test readiness.
---

# TestNexus Regression

## Goal
Select the smallest defensible verification scope, execute approved checks, and report reproducible evidence without concealing failures. TestNexus is a reusable library consumed by other projects; prioritize compatibility.

## Repository context
- Read the target repository's `AGENTS.md` or equivalent instructions first and apply its approval rules.
- Inspect the target POM, Maven profiles, modules, test tags, and CI workflows. In a consumer project, use its documented commands and reporting configuration.
- The root and Playwright POMs in this checkout target Java 27. In a consumer project, identify the resolved TestNexus artifact versions and their documented Java requirements. Check the effective compiler settings, configured Maven toolchains, and JDKs used by Maven and its test forks against the build and artifact requirements. If release requirements are unavailable, inspect the resolved JAR's class-file version.
- Existing documented commands (verify them against the current POM):
  - `mvn clean verify` — default unit tests.
  - `mvn clean verify -Prest-tests` — REST-tagged tests and configured Allure reporting.
  - `mvn clean verify -Pgrpc-tests` — gRPC-tagged tests and configured Allure reporting.
- Read the target repository's README and relevant build documentation. Consult the version-matched TestNexus package instructions for artifact installation or resolution.
- In this checkout, `rest-tests` deletes `${project.basedir}/rest_result` and `grpc-tests` deletes `${project.basedir}/grpc_result` during `initialize`. A tagged `test` or `verify` run reaches that phase even if the command omits `clean`. Check the consumer's effective profile for its cleanup paths.

## Approval boundary
- Repository is read-only by default. Reading files and non-mutating diagnostics are allowed.
- Maven build/test commands normally create or delete files in `target/` or report directories; **describe the command, expected file effects, scope, and obtain explicit approval before running**. `mvn clean` deletes generated output and needs approval.
- Never edit code, tests, POMs, configs, snapshots, baselines, or CI files without separate explicit approval.
- Do not run Docker services, publish artifacts, deploy, or access live environments without approval and configuration review.
- If the user requests a dry run or has not approved execution, provide a test plan only.

## Workflow

### 1. Discover
1. Identify the target Maven project and whether the check should exercise the published or locally installed dependency. For consumer compatibility, verify the resolved coordinates and run from the consumer POM independently of the TestNexus source reactor.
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
1. Record command, working directory, relevant profile, and environment (without secrets). Before a rerun, copy any prior evidence needed for diagnosis to a run-specific location outside all directories the command cleans. Preserve the runner XML, raw Allure results and attachments, and generated HTML where available.
2. Run approved commands; capture exit codes and identify Maven/Surefire/Failsafe report locations from actual configuration.
3. Generate an Allure HTML report by default when the target build has an Allure reporting goal configured, unless the user requests raw results only or limits the run to a particular command. Prefer the configured lifecycle phase (often `verify`) when it fits the approved scope. If raw results already exist, use the configured report goal with the same profile and output properties to generate HTML without rerunning tests. If a test failure prevents the reporting phase from running, use the standalone report goal on the available raw results when approved. Include any report generation in the proposed command scope.
4. Check that the HTML entry point (usually `index.html`) exists before reporting success. Link directly to that file and give the raw results path separately. If the build has no report goal or generation fails, report the reason and the available raw results.
5. When multiple suites run, preserve result provenance and do not merge artifacts in a way that overwrites other tests.
6. For Playwright parallel tests, verify each test has isolated browser context and correctly associated evidence; do not treat a single passing run as proof of race-free behavior.

### 4. Evaluate
- Compare observed outcomes with requested acceptance criteria.
- Count passed, failed, skipped, and aborted tests using authoritative test-runner output; avoid double-counting retries or aggregated suites.
- Distinguish build failures, test assertion failures, environment failures, and missing prerequisites.
- Report zero selected tests as incomplete. When verifying consumer reporting, identify the result JSON for each intended invocation and resolve its attachment references. Inspect raw attachments with synthetic credentials when verifying redaction.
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
