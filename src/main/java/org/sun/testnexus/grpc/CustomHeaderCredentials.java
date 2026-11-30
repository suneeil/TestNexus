package org.sun.testnexus.grpc;

import io.grpc.CallCredentials;
import io.grpc.Metadata;
import io.grpc.Status;

import java.util.concurrent.Executor;
import java.util.function.Function;

public class CustomHeaderCredentials extends CallCredentials {
    private final String accessToken;
    private final String headerName;
    private final Function<String, String> tokenFormatter;

    public CustomHeaderCredentials(String accessToken, String headerName, Function<String, String> tokenFormatter) {
        this.accessToken = accessToken;
        this.headerName = headerName;
        this.tokenFormatter = tokenFormatter;
    }

    @Override
    public void applyRequestMetadata(RequestInfo requestInfo, Executor appExecutor, MetadataApplier applier) {
        appExecutor.execute(() -> {
            try{
                Metadata headers = new Metadata();
                Metadata.Key<String> customKey = Metadata.Key.of(headerName, Metadata.ASCII_STRING_MARSHALLER);
                headers.put(customKey, tokenFormatter.apply(accessToken));
                applier.apply(headers);
            } catch (Exception e) {
                applier.fail(Status.UNAUTHENTICATED.withCause(e));
            }
        });
    }
}
