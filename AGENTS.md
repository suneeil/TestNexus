# Planing to have TestNexus structure structure as 
TestNexus/
│
├── AGENTS.md
├── pom.xml
├── README.md
├── JAR_BUILD.md
│
├── src/
│   ├── main/java/org/sun/testnexus/
│   │   ├── rest/
│   │   ├── grpc/
│   │   ├── io/
│   │   ├── report/
│   │   ├── telemetry/
│   │   ├── async/
│   │   └── common/
│   └── test/
│
├── docs/
│   ├── architecture.md
│   ├── playwright-implementation-plan.md
│   ├── testing-standards.md
│   └── reporting-contract.md
│
├── .agents/
│   └── skills/
│       ├── implement-feature/
│       │   └── SKILL.md
│       ├── run-regression/
│       │   └── SKILL.md
│       └── analyze-failures/
│           └── SKILL.md
│
├── testnexus-playwright/
│   ├── pom.xml
│   └── src/
│       ├── main/java/
│       └── test/java/
│
├── observability/
│
└── .github/
└── workflows/


## Project Structure & Module Organization

TestNexus is a Java 27. Maven-based test automation library providing reusable REST, gRPC, reporting, and other testing utilities.

### Current Repository Structure

- `testnexus-playwright/` contains the optional Playwright Java module.
- `pom-reactor.xml` aggregates the root library and Playwright module.

- `src/main/java/org/sun/testnexus/` contains production code grouped by capability: `rest`, `grpc`, `io`, `report`, `telemetry`, `async`, and `common`.
- `src/test/java/` contains JUnit 5 tests.
- `src/test/resources/` contains test fixtures.
- `observability/` contains Docker Compose, Prometheus, OpenTelemetry Collector, and Grafana configuration.
- `.github/workflows/` contains CI/CD workflows, where present.
- `README.md` and `JAR_BUILD.md` document usage and publishing.
- `target/` contains generated build artifacts and must not be committed.

### Planned Repository Organization

The following structure is proposed and must not be assumed to exist until implemented:

- `docs/architecture.md` — framework architecture, components, dependencies, and design decisions.
- `docs/playwright-implementation-plan.md` — approved Playwright Java implementation roadmap.
- `docs/testing-standards.md` — testing conventions, assertions, isolation, and quality requirements.
- `docs/reporting-contract.md` — Allure reporting conventions and consumer artifact locations.
- `.agents/skills/implement-feature/SKILL.md` — reusable feature implementation workflow.
- `.agents/skills/run-regression/SKILL.md` — Maven regression execution and result verification.
- `.agents/skills/analyze-failures/SKILL.md` — failure investigation and diagnosis workflow.

### Repository Evolution Rules

- Inspect the actual repository structure before making architectural assumptions.
- Do not create planned directories or files without explicit approval.
- Do not restructure the existing Maven project solely to match this proposed layout.
- Preserve existing public APIs, Maven coordinates, and consumer compatibility unless migration is explicitly approved.
- Keep Playwright dependencies optional for REST/gRPC-only consumers.
- Keep application-specific Page Objects and test scenarios in consumer repositories.
- Update this section when approved structural changes are implemented.
- Treat `AGENTS.md` as the entry point for repository instructions and refer to detailed documentation and skills when relevant.


## Agent Skills

Reusable Codex skills are located under `.agents/skills/`.

- `testnexus-regression`: Select and verify relevant
  REST, gRPC, shared-library, and Playwright tests.
- `testnexus-failure-analysis`: Investigate test
  failures using logs, Allure results, and source code.

Use these skills when the task matches their purpose.
Follow the repository's approval-before-modification
rules at all times.
