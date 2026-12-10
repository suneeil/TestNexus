# REST and gRPC consumer tests with managed access tokens

Create one token manager per service identity and reuse it for the lifetime of the consumer test suite. These JUnit 5 examples use the provider-bound API in `org.sun.testnexus.auth`. They assume the consumer supplies its own token-fetching client, test configuration, and generated gRPC classes.

## Shared token setup

Place this fixture in the consumer’s test sources. The consumer’s auth client makes the token-endpoint POST with its configured credentials and supplies the absolute expiry in epoch milliseconds. For a JSON response like `{"data":{"token":"..."}}`, extract the token using `response.jsonPath().getString("data.token")`. Obtain the expiry from the issuer or its documented lifetime. A response with only a token and no known expiry can still be used directly in a request.

```java
import org.sun.testnexus.auth.AccessToken;
import org.sun.testnexus.auth.TokenManager;

final class BillingTestAuth {
    static final TokenManager TOKENS = new TokenManager(() -> {
        var result = BillingAuthClient.fetchToken();
        return new AccessToken(result.token(), result.expiresAtEpochMillis());
    });

    private BillingTestAuth() {}
}
```

These examples share a manager because they assume the same token is valid for both endpoints. Create separate fixtures when the REST and gRPC services use different identities, scopes, or audiences. Configure the token-fetching client with a bounded timeout and keep credential-bearing request fields and token response bodies out of reports and logs.

## REST test

Keep stable headers on the origin client and obtain the bearer token when building each authenticated request. The same per-request headers also work with `RestUtils.get("billing", ...)` when the suite uses a configured host name.

```java
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sun.testnexus.report.RestAllureExtension;
import org.sun.testnexus.rest.RestUtils;

@ExtendWith(RestAllureExtension.class)
class BillingRestTest {
    private final RestUtils.OriginClient billing =
            RestUtils.at(System.getenv("BILLING_REST_ORIGIN"))
                    .withHeaders(Map.of("Accept", "application/json"));

    @Test
    void listsAccounts() {
        var response = billing.get("/accounts",
                Map.of("Authorization", "Bearer " + BillingTestAuth.TOKENS.getToken()),
                null, null);

        response.then().statusCode(200);
    }

    @Test
    void rejectsAnInvalidToken() {
        billing.get("/accounts",
                Map.of("Authorization", "Bearer invalid-test-token"),
                null, null)
                .then().statusCode(401);
    }
}
```

REST Assured exposes the service response time through `response.getTime()`. The REST Allure response attachment includes that time. Token retrieval in this example happens before the service request, so it falls outside the service timing.

## Testing tokens with different permissions

Create a manager for each permission set. In this example, the issuer grants the reader permission to list accounts and the writer permission to create them. `BillingAuthClient.fetchToken(credentials)` represents your token-endpoint POST using the selected client ID and secret. It extracts `data.token` and supplies the known expiry.

```java
final class BillingPermissionTokens {
    static final TokenManager READER = new TokenManager(() -> {
        var result = BillingAuthClient.fetchToken(readerCredentials());
        return new AccessToken(result.token(), result.expiresAtEpochMillis());
    });

    static final TokenManager WRITER = new TokenManager(() -> {
        var result = BillingAuthClient.fetchToken(writerCredentials());
        return new AccessToken(result.token(), result.expiresAtEpochMillis());
    });

    private BillingPermissionTokens() {}

    // Supply readerCredentials() and writerCredentials() from your test configuration.
}
```

Add a test like this to `BillingRestTest`. The same create request is first denied with a valid reader token, then accepted with a valid writer token. Use an isolated test account fixture and the status codes defined by your API contract.

```java
@Test
void onlyWriterCanCreateAnAccount() {
    String account = """
            {"name":"Permission test account"}
            """;

    billing.get("/accounts", bearer(BillingPermissionTokens.READER), null, null)
            .then().statusCode(200);

    billing.post("/accounts", account, jsonBearer(BillingPermissionTokens.READER), null, null)
            .then().statusCode(403);

    billing.post("/accounts", account, jsonBearer(BillingPermissionTokens.WRITER), null, null)
            .then().statusCode(201);
}

private static Map<String, String> bearer(TokenManager tokens) {
    return Map.of("Authorization", "Bearer " + tokens.getToken());
}

private static Map<String, String> jsonBearer(TokenManager tokens) {
    return Map.of("Authorization", "Bearer " + tokens.getToken(),
            "Content-Type", "application/json");
}
```

For gRPC, construct separate authenticated stubs using `BillingPermissionTokens.READER::getToken` and `BillingPermissionTokens.WRITER::getToken` with `AccessTokenClientInterceptor`. For a protected RPC, assert `PERMISSION_DENIED` for the reader and verify the expected response for the writer.

## gRPC test

Use the existing authentication interceptor with `TOKENS::getToken`. Register it on the reporting channel so the token is obtained before the reporting interceptor starts its RPC timer. Replace the sample stub and message names with the classes generated from your service’s proto.

```java
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.grpc.Channel;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sun.testnexus.grpc.AccessTokenClientInterceptor;
import org.sun.testnexus.report.GrpcAllureExtension;
import org.sun.testnexus.report.GrpcReports;

// Import the generated AccountsGrpc and GetAccountRequest types from your service.

@ExtendWith(GrpcAllureExtension.class)
class BillingGrpcTest {
    @Test
    void fetchesAnAccount() {
        ManagedChannel transport = ManagedChannelBuilder
                .forTarget(System.getenv("BILLING_GRPC_TARGET"))
                .useTransportSecurity()
                .build();

        try {
            Channel authenticatedChannel = ClientInterceptors.intercept(
                    GrpcReports.instrument(transport),
                    new AccessTokenClientInterceptor(BillingTestAuth.TOKENS::getToken));

            var stub = AccountsGrpc.newBlockingStub(authenticatedChannel)
                    .withDeadlineAfter(5, TimeUnit.SECONDS);
            var request = GetAccountRequest.newBuilder().setId("account-123").build();

            assertEquals("account-123", stub.getAccount(request).getId());
        } finally {
            transport.shutdownNow();
        }
    }
}
```

The gRPC Allure response attachment includes the measured RPC duration. Both reporting integrations mask `Authorization` by default. The consumer’s Allure build configuration generates HTML from the test results.
