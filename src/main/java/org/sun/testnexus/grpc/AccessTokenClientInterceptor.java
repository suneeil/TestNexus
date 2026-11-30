package org.sun.testnexus.grpc;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;

public class AccessTokenClientInterceptor implements ClientInterceptor {

    private final TokenProvider tokenProvider;

    public AccessTokenClientInterceptor(TokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method,
            CallOptions callOptions,
            Channel next) {

        return new ForwardingClientCall.SimpleForwardingClientCall<>(
                next.newCall(method, callOptions)) {

            @Override
            public void start(
                    Listener<RespT> responseListener,
                    Metadata headers) {

                String token = tokenProvider.getToken();

                headers.put(
                        Metadata.Key.of(
                                "Authorization",
                                Metadata.ASCII_STRING_MARSHALLER),
                        "Bearer " + token);

                super.start(responseListener, headers);
            }
        };
    }
}