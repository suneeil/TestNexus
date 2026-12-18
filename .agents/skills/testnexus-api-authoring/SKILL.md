---
name: testnexus-api-authoring
description: Author or extend TestNexus JUnit 5 REST and gRPC tests from requirements, OpenAPI, protobuf contracts, or existing consumer examples. Use for API scenario design, dependent calls, authentication, and response assertions.
---

# TestNexus API Authoring

1. Read the consumer's repository instructions, POM, and nearest API tests. Identify the resolved TestNexus version, Java and Maven requirements, test profiles and tags, client helpers, fixtures, credential source, and reporting conventions. Confirm APIs against that version's sources or documentation. The TestNexus README and the version-matched `DynamicGrpcClient.md` describe reporting and descriptor-based calls.
2. Use the contract and requirements to choose cases. For an OpenAPI document or a multi-operation change, map the relevant operation, inputs, expected status and response, and cleanup to the tests when that helps review. Flag behavior the contract leaves unspecified instead of guessing.
3. Use the consumer's existing clients first. For REST, use `RestUtils.at(origin)` when supported and assert the status and relevant response fields with REST Assured or the consumer's assertion utilities. For gRPC, prefer existing generated stubs and reuse `GrpcClientUtil.createGrpcStubWithCredentials(...)` where applicable. For descriptor-based unary calls, use `DynamicGrpcClient.request(...)` with the contract's local descriptor set and fully qualified service and method.
4. Keep dependent calls in one test. Assert the prerequisite response, extract the needed identifier from a typed response or with `JsonPathUtils.readJsonPath(...)`, and pass it to the next call. Use test-owned data and the consumer's cleanup conventions. Choose field, schema, or structural comparisons according to what the contract guarantees.
5. Reuse the consumer's test credential source and reporting setup. For authenticated reporting checks, use synthetic credentials and a local fixture. Verify that the fixture receives the expected credentials and that raw Allure attachments omit their values. Header and metadata masking does not cover payload fields. Where supported, set `testNexus.report.include-payloads=false` on the test JVM when form parameters or REST or gRPC bodies may contain secrets. Check the resolved version's reporting guide for capture behavior.
6. After authoring, pause before handing off to `testnexus-regression`. Show the focused Maven command or scope and expected outputs, including Allure HTML when configured. Ask whether to **run these tests once**, **run focused authored tests without asking again in this session**, or **stop after authoring**. Wait for the answer before executing. If the user already authorized this run or granted matching session permission, proceed using the regression workflow. Confirm that the intended tests ran through the consumer POM against its resolved TestNexus dependency.
7. If compilation or a test fails, preserve the run evidence and pause before handing off to `testnexus-failure-analysis`. Identify the failed run and ask whether to **analyze this failure once**, **analyze failures from these runs without asking again in this session**, or **stop and report the failure**. Wait for the answer unless the user already authorized the analysis or granted matching session permission. Use existing evidence to diagnose the failure. Make corrections or rerun only within approved scope.
8. Keep session permissions separate for test execution and failure analysis. Apply each grant only in the current conversation, for the project and scope the user approved. Honor revocation immediately and ask again if the scope expands. Never persist grants to files, memory, or future sessions. Session grants remain subject to repository and tool approval requirements. A request for authoring only skips both handoffs.
9. Report implemented cases, commands actually run, test counts, and pending checks. Link the verified HTML entry point or available raw evidence. If a companion skill is unavailable, use the consumer build or available evidence for the corresponding check after the same approval checkpoint.

Use the interactive question tool when available and ask in chat otherwise. Silence does not grant approval.

## Reuse TestNexus utilities

Before adding helper code, check the consumer's existing helpers and the public APIs in its resolved TestNexus version. Reuse a utility when it meets the scenario's requirements and conventions. Add only the missing behavior, such as a service-specific call, fixture, or mapping. Verify availability and semantics from version-matched documentation, sources, or the resolved JAR.

| Need | Utilities to check |
|---|---|
| Wait for an asynchronous result | Use `AwaitUtility` if the resolved version exposes it, or the suite's existing polling utility. Poll a meaningful condition with a bounded timeout when the contract allows eventual consistency. |
| Obtain or refresh credentials | Reuse the consumer's credential provider and `TokenManager` where available. Supply the configured `AccessTokenProvider` when the consumer needs a token manager. |
| Read configuration or fixtures | Check `common` and `io` for the required semantics, including `PropertyFileUtil`, `ResourceUtil`, `FileUtil`, and `YamlUtils`. |
| Extract or compare response data | Use `JsonPathUtils` for REST field extraction, the consumer's Jackson mapper or `JsonUtils` for typed JSON mapping, and `JsonCompareUtil` when its comparison rules match the contract. Use generated protobuf getters for gRPC responses. Extract a consumer response helper only for repeated mapping or traversal. |
| Attach evidence | Use the consumer's configured TestNexus reporting integration, such as `@RestReport` or `@GrpcReport` where supported. Follow the redaction guidance above. |
| Observe telemetry | Reuse the configured TestNexus telemetry integration, such as `OpenTelemetryTestExtension`, when telemetry is part of the scenario. |

## Consumer clients, requests, and fixtures

Follow the consumer's existing conventions. In a new project, keep protocol-specific helpers beside the REST or gRPC tests. Share configuration and fixture code across protocols only when both use it. Keep a short, one-off request inline. When several tests need the same operation, put it in a service-specific client such as `SchemaClient`.

- **REST** — The fixture supplies the configured base URL and authentication. The client applies those settings to a fresh request, binds path or query parameters, and sends any body supplied by the caller. Return the REST Assured response or the consumer's existing equivalent so tests can inspect status, headers, and body.
- **gRPC** — Reuse generated stubs from the contract or a dependency when available. Let the fixture create and close the channel and supply the configured stub. A service client can wrap a repeated RPC such as `GetSchema` and build its simple request from the schema ID. Keep the full request accessible when tests need to control individual fields or inspect the gRPC status.
- **Payloads** — Build simple requests in the test or client method. Add a service-specific payload builder when tests share complex JSON or protobuf messages. Keep case-specific values, omitted fields, and malformed payloads visible in the test. Allow direct client or stub access when the convenience method would hide a detail being tested.

Keep business assertions in the test. For prerequisite calls, assert success before passing response data into the next operation.

## Endpoint configuration and CI

Reuse the consumer's configuration loader and endpoint keys. If a new project needs a real service endpoint and has no convention, put non-secret defaults or documented placeholders in `src/test/resources/testnexus.properties`. Read configuration through a small shared helper when multiple tests need it. Give JVM properties precedence over environment variables, then file defaults, and fail clearly if a required endpoint is missing. Document the actual keys. Use the corresponding REST base URL or gRPC target when constructing the client.

Keep service credentials in environment variables backed by GitHub Actions secrets. Keep loopback and browser-routing fixtures self-contained by deriving their endpoints at runtime. Live service tests should use an explicit profile or tag, with endpoint variables and secrets supplied by CI. Keep tests independent of IDE settings and machine-specific paths, and verify them through the consumer Maven command.
