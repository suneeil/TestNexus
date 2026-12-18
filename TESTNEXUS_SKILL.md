# Task: Analyze TestNexus and Recommend AI Skills

You are working in the TestNexus Java automation framework repository.

## Objective

Analyze the existing TestNexus framework and recommend useful AI agent skills that can help consumer projects create, execute, debug, and maintain automated tests.

Do not create or modify any files during this analysis.

## Phase 1: Repository Analysis

Inspect:

* Maven modules and dependencies.
* Public Java classes, methods, and annotations.
* REST API testing utilities.
* gRPC testing utilities.
* Playwright Java integration.
* Authentication and token management.
* JSON utilities and assertion capabilities.
* Allure reporting and evidence collection.
* Parallel execution support.
* Existing test classes and examples.
* Existing documentation and skills.

Identify the framework's actual capabilities. Do not assume that a feature exists without inspecting its implementation.

## Phase 2: Identify Consumer Workflows

Evaluate how consumers can use TestNexus for:

1. Creating REST API tests.
2. Creating gRPC tests.
3. Creating Playwright UI tests.
4. Generating test scenarios from Swagger/OpenAPI.
5. Creating dependent API tests (API chaining).
6. Writing complex response validations.
7. Executing regression suites.
8. Analyzing test failures.
9. Generating Allure reports.
10. Troubleshooting framework configuration.

## Phase 3: Evaluate Whether Skills Are Necessary

For each workflow, determine whether it is best handled by:

* Existing Claude Code or Codex capabilities.
* A reusable AI skill.
* Existing TestNexus Java classes.
* A new Java framework capability.
* An MCP tool, only if genuinely beneficial.

Avoid recommending skills that duplicate existing coding-agent functionality or Java utilities.

Do not create one skill per Java class.

## Phase 4: Recommend Skills

For each proposed skill, provide:

* Skill name.
* Purpose.
* Trigger conditions.
* Consumer use case.
* Existing TestNexus classes and methods it should use.
* Required inputs.
* Expected outputs.
* Dependencies.
* Implementation complexity.
* Maintenance considerations.
* Whether the skill belongs in TestNexus or the consumer repository.

Prioritize skills as P0, P1, or P2.

## Phase 5: Architecture Recommendations

Recommend:

1. A maintainable skill directory structure.
2. How skills should be distributed to consumer repositories separately from Maven JARs.
3. How skill versions should remain compatible with TestNexus versions.
4. How to avoid duplicating instructions across skills.
5. How to validate that skills work with real consumer projects.
6. Any gaps in the framework that should be fixed before creating a skill.

## Deliverable

Provide a detailed analysis and a prioritized recommendation table.

Identify the smallest set of high-value skills to implement first.

Do not generate SKILL.md files or modify source code yet.

Wait for my approval before implementation.
