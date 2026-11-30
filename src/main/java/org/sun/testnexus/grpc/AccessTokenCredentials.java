package org.sun.testnexus.grpc;

import io.grpc.CallCredentials;
import io.grpc.Metadata;
import io.grpc.Status;
import java.util.concurrent.Executor;
import java.util.function.Function;

public class AccessTokenCredentials<T> extends CallCredentials {

    private final T accessToken;
    private final Metadata.Key<String> authorizationMetadataKey;
    private final Function<T, String> tokenFormatter;

    /**
     * @param accessToken access token
     * @param headerName e.g. AUTHORIZATION_METADATA_KEY
     */
    public AccessTokenCredentials(
            T accessToken,
            String headerName,
            Function<T, String> tokenFormatter) {

        this.accessToken = accessToken;
        this.authorizationMetadataKey =
                Metadata.Key.of(headerName, Metadata.ASCII_STRING_MARSHALLER);
        this.tokenFormatter = tokenFormatter;
    }

    @Override
    public void applyRequestMetadata(
            RequestInfo requestInfo,
            Executor appExecutor,
            MetadataApplier applier) {

        appExecutor.execute(() -> {
            try {
                Metadata headers = new Metadata();
                headers.put(
                        authorizationMetadataKey,
                        tokenFormatter.apply(accessToken));

                applier.apply(headers);
            } catch (Throwable e) {
                applier.fail(Status.UNAUTHENTICATED.withCause(e));
            }
        });
    }

    @Override
    public void thisUsesUnstableApi() {
        // Required override, no implementation needed
    }
}
