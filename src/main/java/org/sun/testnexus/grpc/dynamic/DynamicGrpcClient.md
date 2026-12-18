# DynamicGrpcClient Usage Guide

`DynamicGrpcClient` invokes unary gRPC methods from JSON without generated Java
stubs. It reads the service and message definitions from a protobuf descriptor-set
(`.protoset`) file and returns the response as JSON.

## 1. Create a protoset file

Generate a descriptor set from the service's `.proto` files. Include imported
definitions so the client can resolve every message type:

```bash
protoc \
  --proto_path=src/test/proto \
  --include_imports \
  --descriptor_set_out=src/test/resources/user-service.protoset \
  src/test/proto/user_service.proto
```

Add another `--proto_path` for each directory containing imported proto files.
The service name passed to the client must be the fully qualified name declared
by the proto package, such as `com.example.user.UserService`.

## 2. Basic JUnit 5 usage with Allure

Annotate the test class with `@GrpcReport`. `DynamicGrpcClient` installs the
Allure interceptor automatically, so a reporting interceptor does not need to be
passed to its constructor.

```java
import org.junit.jupiter.api.Test;
import org.sun.testnexus.grpc.dynamic.DynamicGrpcClient;
import org.sun.testnexus.report.GrpcReport;

import static org.assertj.core.api.Assertions.assertThat;

@GrpcReport
class UserServiceTest {

    @Test
    void getsUser() throws Exception {
        try (DynamicGrpcClient client = new DynamicGrpcClient(
                "localhost",
                9090,
                "com.example.user.UserService",
                "src/test/resources/user-service.protoset")) {

            String response = client.request(
                    "GetUser",
                    """
                    {
                      "id": "123"
                    }
                    """);

            assertThat(response).contains("123");
        }
    }
}
```

Use try-with-resources so the managed channel is always shut down.

## 3. TLS

The five-argument constructor accepts a TLS flag:

```java
try (DynamicGrpcClient client = new DynamicGrpcClient(
        "api.example.com",
        443,
        true,
        "com.example.user.UserService",
        "src/test/resources/user-service.protoset")) {

    String response = client.request("GetUser", "{\"id\":\"123\"}");
}
```

Set the flag to `false` for plaintext connections. The current API uses the JVM
and gRPC default trust configuration; it does not accept custom certificates.

## 4. Authentication and complete configuration

The complete constructor supports JSON field-name selection, a default bearer
token, and optional custom gRPC interceptors:

```java
try (DynamicGrpcClient client = new DynamicGrpcClient(
        "api.example.com",
        443,
        true,
        "com.example.user.UserService",
        "src/test/resources/user-service.protoset",
        true,                       // preserve proto_field_names in response JSON
        System.getenv("API_TOKEN"), // default bearer token
        customInterceptor)) {

    String response = client.request("GetUser", "{\"id\":\"123\"}");
}
```

Do not pass `GrpcReports.clientInterceptor()` or
`AllureGrpcClientInterceptor`; Allure reporting is already installed. Explicitly
supplied Allure interceptors are ignored to prevent duplicate attachments.

### Override the token for one request

```java
String response = client.request(
        "GetUser",
        "{\"id\":\"123\"}",
        perRequestToken);
```

The per-request token takes precedence over the constructor's default token.

### Set a request timeout

```java
String response = client.request(
        "GetUser",
        "{\"id\":\"123\"}",
        perRequestToken,
        30L);
```

Timeouts are expressed in seconds. Overloads without a timeout use 60 seconds.
The client retries `UNAVAILABLE` once, for a maximum of two attempts.

## 5. Allure output

For each request made inside an active `@GrpcReport` test or fixture, Allure
receives attachments similar to:

```text
01 - gRPC Request - com.example.user.UserService/GetUser
01 - gRPC Response - OK - com.example.user.UserService/GetUser
```

The attachments include the service/method, call type, authority, request and
response bodies, metadata, final status, trailers, and duration. Calls still work
without `@GrpcReport`, but they will not have an active TestNexus reporting
context to receive these attachments.

Run the gRPC suite and generate its report with:

```bash
mvn verify -Pgrpc-tests
```

The Maven profile writes results to `grpc_result/allure-results` and the HTML
report to `grpc_result/allure-report`.

### Sensitive metadata

The token is sent in both `Authorization` and `x-user-id`. TestNexus masks both
metadata values in Allure by default. Add custom credential header names with
the comma-separated `testNexus.report.masked-headers` setting.

For suites that send credentials or other sensitive data in payloads, omit
request and response bodies and REST form parameters from TestNexus attachments:

```bash
mvn verify -Pgrpc-tests \
  -DtestNexus.report.include-payloads=false
```

Payload capture is enabled by default and does not mask individual fields.
Keep credentials out of URLs, status descriptions, and custom logs, which are
outside the payload setting. Attachment bodies default to a 1 MiB limit.
Configure a different positive limit
with `-DtestNexus.report.max-body-bytes=524288`.

## 6. Parallel execution

`DynamicGrpcClient` is not thread-safe. Create a separate instance for each test
or thread and never keep one shared static client for parallel tests:

```java
@Test
void firstCall() throws Exception {
    try (DynamicGrpcClient client = newClient()) {
        client.request("FirstMethod", "{}");
    }
}

@Test
void secondCall() throws Exception {
    try (DynamicGrpcClient client = newClient()) {
        client.request("SecondMethod", "{}");
    }
}
```

## 7. Current limitations

- Only unary RPC calls are supported.
- The client requires a local protoset file; server reflection is not supported.
- Custom TLS certificates and channel credentials are not configurable through
  this class.
- Unknown JSON request fields are ignored.
- The method name is case-sensitive and must exactly match the proto method.

## 8. Common errors

`Service '...' not found in protoset` means the fully qualified service name is
incorrect or the service proto was not included when generating the protoset.

`Method '...' not found in service` means the method name does not exactly match
the method declared in the selected service.

Descriptor validation errors usually mean imported definitions are absent.
Regenerate the descriptor set with `--include_imports` and the required
`--proto_path` values.

`Channel is not open or has been shut down` means `request(...)` was called after
`close()` or `closeChannel()`. Create a new client instance before retrying.
