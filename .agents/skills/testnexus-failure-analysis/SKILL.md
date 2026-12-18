---
name: testnexus-failure-analysis
description: Diagnose failed TestNexus Maven/JUnit 5 REST, gRPC, and Playwright tests using stack traces, Surefire/Failsafe XML, Allure evidence, application logs, and relevant source changes. Use when tests fail, regressions appear, reports show errors, or the user asks for root-cause analysis.
---

# TestNexus Failure Analysis

## Goal
Produce an evidence-based root-cause hypothesis, distinguish test/framework/application/environment failures, and propose the smallest safe correction. Diagnosis is not permission to edit.

## Repository context
- Read the target repository's `AGENTS.md` or equivalent instructions first and apply its approval rules.
- Inspect the target Maven modules, active profiles, test filters, and reporting configuration. For a consumer build, identify the resolved TestNexus artifact version and follow the consumer or CI configuration for steps, logs, and output paths.
- Common sources include Maven output, `target/surefire-reports/`, `target/failsafe-reports/` (if configured), configured Allure results, CI logs, application logs, and Playwright screenshots/videos/traces (if present).

## Approval boundary
- Read-only inspection and non-mutating diagnostics are allowed.
- **Before rerunning Maven tests or generating diagnostic artifacts, obtain explicit approval** because execution writes output files; disclose any `clean` deletion.
- Before changing any source, test, configuration, dependency, fixture, report, or baseline, present proposed edits and request explicit approval.
- After approval, stay within approved scope. If the root cause requires wider changes, ask again.
- Do not access live endpoints or expose credentials without approval.

## Workflow

### 1. Collect evidence
1. Ask for or locate the exact failing command, timestamp/run, environment, commit, test identifier, and exit status when available.
2. Inspect the first meaningful error, complete causal stack trace, and relevant Surefire/Failsafe XML.
3. Find the raw Allure result for the same test invocation and follow its attachment references. Confirm the artifacts belong to the failing run, especially across retries, parallel workers, and report aggregation. Check generated HTML separately. If the expected evidence is missing, determine which stage failed before attributing a cause.
4. For REST/gRPC, inspect sanitized request/response metadata, status, latency, deadlines, and service availability; avoid disclosing payload secrets.
5. For Playwright, inspect screenshots, traces, video, console errors, page source, locator failures, browser/context lifecycle, and test-to-artifact association.
6. Compare with recent code/configuration changes and prior known-good runs if evidence exists.

### 2. Classify failure
Use one or more of:
- **Application defect:** observed behavior violates an established contract.
- **Test defect:** incorrect expectation, locator, setup, fixture, or cleanup.
- **Framework defect:** TestNexus lifecycle, reporting, configuration, or shared utility failure.
- **Environment/infrastructure:** unavailable dependency, auth/configuration issue, DNS/network failure, resource limits, browser installation issue.
- **Timing/concurrency:** race, improper resource sharing, eventual consistency, or timeout; do not automatically classify as flaky.
- **Undetermined:** evidence insufficient; explicitly say so.

### 3. Investigate root cause
1. Group failures by common stack trace, endpoint, error code, component, timing, or environment rather than analyzing every symptom independently.
2. Form hypotheses ranked by supporting evidence; separate **observed facts** from **inferences**.
3. Identify the earliest plausible failure in a causal chain (e.g., setup error causing downstream failures).
4. Check whether failure reproduces in the same environment and whether it is new relative to the baseline; reruns require approval.
5. Avoid attributing causation to a recent change without evidence.
6. Propose targeted diagnostics or a minimal corrective change, explaining expected impact and risks.

### 4. Repair loop (only after approval)
1. Implement the smallest approved change, ideally with a regression test.
2. Execute approved focused verification, then relevant broader regression checks.
3. If still failing, inspect new evidence before another change.
4. Limit to **three evidence-driven repair attempts** per issue; stop and report if unresolved.
5. Request renewed approval for scope expansion, new external operations, or destructive actions.

## Playwright-specific diagnostic checklist
- Was a new browser context/page created per test?
- Did Playwright objects stay on their owning thread?
- Was the screenshot captured before page/context teardown?
- Was video finalized by closing the context before attaching?
- Was tracing started and stopped properly?
- Did artifacts attach to the correct test in parallel runs?
- Is a locator stable and using Playwright's auto-waiting rather than arbitrary sleeps?
- Is the failure due to UI behavior, test data, authentication state, or an environment outage?

## REST/gRPC-specific diagnostic checklist
- Endpoint/host, method/RPC, status/code, sanitized payload contract.
- Timeouts, deadlines, retries, backoff, and network availability.
- Authentication, test-data setup, service dependency readiness.
- Whether an upstream failure caused cascading downstream failures.
- Whether retries or sleeps would hide the root cause (do not add them without a justified contract).

## Report format
### Failure summary
- Failing test(s), command, environment, run/commit.
- Observed error and supporting evidence locations.

### Diagnosis
- Classification and confidence (**high / medium / low**).
- Facts versus hypotheses.
- Most likely root cause and competing explanations.
- Scope/impact on other tests or consumers.

### Proposed action
- Minimal proposed correction or next diagnostic step.
- Files that would change, tests to add/run, and risks.
- Explicit approval required before edits or reruns.

### Verification
- Commands actually executed and exit statuses.
- Results, unresolved failures, and missing evidence.
- State **VERIFIED**, **NOT VERIFIED**, or **BLOCKED**; never claim a fix worked without a successful check.

## Guardrails
- Never edit tests to match buggy behavior without an approved requirement change.
- Never delete evidence, reset baselines, suppress errors, disable tests, or add arbitrary waits to hide failures.
- Never present a hypothesis as a confirmed root cause.
- Never leak tokens, credentials, customer data, or sensitive request/response bodies.
