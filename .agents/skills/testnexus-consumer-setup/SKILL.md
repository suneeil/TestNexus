---
name: testnexus-consumer-setup
description: Create or configure a consumer Maven project for TestNexus REST, gRPC, or Playwright tests. Use for initial project layout, dependencies, test plugins, and Allure output setup.
---

# TestNexus Consumer Setup

## Ask before scaffolding

Inspect the selected workspace for repository instructions, an existing POM or Maven wrapper, parent POMs, modules, tests, and report settings. Treat the opened folder as the default project root for an empty workspace. In an existing Maven build, infer coordinates and conventions from the POM and identify the target module.

Ask only about choices still needed. Use an interactive question tool when available and chat otherwise. Group the questions so the user can answer in one reply.

- **Project** — For an empty folder, suggest its name as the Maven artifact ID and ask for the group ID if missing. In a multi-module build, ask which module to configure if unclear.
- **Test suites** — Ask which of REST, gRPC, and Playwright UI to enable. Allow any combination and configure only the selected suites.
- **Dependency source** — If the version or source remains unclear, ask whether to use an installed artifact or a release from the package registry. Offer a version only when supported by local evidence or release documentation.

Honor answers already provided. Summarize consequential defaults in the result. Follow repository approval rules for edits and execution.

## Configure the build

1. Create a POM and standard test directories (`src/test/java` and `src/test/resources` as needed) for a new project. Preserve existing modules, parent POMs, profiles, plugin configuration, and test layout when extending a project.
2. Use `org.sun.testnexus:testNexus` for REST or gRPC and `org.sun.testnexus:testnexus-playwright` for UI, with test scope when used only by tests. Verify artifact availability and JDK compatibility against the chosen version. Follow the version-matched TestNexus package guide (`JAR_BUILD.md`) for registry or local installation details. Keep registry credentials in Maven settings or CI secrets.
3. Reuse existing version management and compiler and test-runner plugins. Ensure JUnit Jupiter tests are discovered and the compiler release and test JVM match the artifact requirements. Add or reuse profiles or tags when the suites need independent execution. For UI, check the version-matched Playwright module guide for browser installation and any AspectJ setup needed for automatic native action steps. Preserve existing JVM agents.
4. Default generated files to a per-suite or per-module directory under `${project.build.directory}`, typically `target/`. Pass `allure.results.directory` to the test JVM and point the Allure Maven plugin at that same directory. Use separate paths for raw `allure-results/`, HTML `allure-report/`, runner XML, and optional UI evidence. Bind the Allure report goal to `verify` when HTML is requested. Preserve the project's established output paths if the user has not asked to change them.
5. Include a minimal loopback REST or gRPC fixture or a locally routed Playwright smoke test for each selected suite when smoke coverage is in scope. Use synthetic credentials if the test exercises authentication. For contract-based API tests, use the API authoring workflow when available.

## Verify and hand off

Use the consumer POM and resolved Maven dependencies. Run focused checks with the selected profiles and fail on zero tests. Use `verify` when checking HTML output. Check runner counts, the raw results, and the HTML entry point independently. Keep results from repeat runs distinguishable when comparing evidence.

Report the project root, enabled suites, dependencies and Java version, commands and outcomes, and actual output paths. Link to individual report files when available. Identify any build or report check that could not be run.

## GitHub Actions

When CI setup is requested, add or extend the consumer's GitHub Actions workflow. Use the JDK required by the resolved artifact, prefer the Maven wrapper if present, and run the same selected Maven `verify` commands used locally. Enable failure on zero tests. Configure artifact resolution through the consumer's registry settings and workflow secrets when required. Install the selected Playwright browser and its dependencies for UI jobs.

Run self-contained smoke tests without service credentials. For live service suites, pass REST base URLs or gRPC targets through repository or environment variables, and inject credentials from GitHub Actions secrets. Keep non-secret local defaults in the consumer's test properties file when it uses one, and document the override keys. Preserve separate suite output paths under `target/`. Upload available Surefire XML and Allure artifacts even when tests fail, using the project's evidence retention and access conventions.
