package org.sun.testnexus.report;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ForwardingClientCallListener;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;

import java.util.Set;

/** Captures unary gRPC calls and associates asynchronous callbacks with their initiating test. */
public final class AllureGrpcClientInterceptor implements ClientInterceptor {
    private static final String MASK = "******";

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
        ClientCall<ReqT, RespT> delegate = next.newCall(method, callOptions);
        return new ReportingClientCall<>(delegate, method, next.authority());
    }

    private static final class ReportingClientCall<ReqT, RespT>
            extends ForwardingClientCall.SimpleForwardingClientCall<ReqT, RespT> {
        private final MethodDescriptor<ReqT, RespT> method;
        private final String authority;
        private ReportContext reportContext;
        private int sequence;
        private long startedNanos;
        private volatile String responseBody = "<empty>";
        private volatile Metadata responseHeaders;
        private Metadata requestHeaders;

        private ReportingClientCall(ClientCall<ReqT, RespT> delegate,
                                    MethodDescriptor<ReqT, RespT> method,
                                    String authority) {
            super(delegate);
            this.method = method;
            this.authority = authority;
        }

        @Override
        public void start(Listener<RespT> responseListener, Metadata headers) {
            reportContext = ReportContextRegistry.current().orElse(null);
            if(reportContext != null) {
                sequence = reportContext.nextCallSequence();
                startedNanos = System.nanoTime();
                requestHeaders = headers;
            }
            super.start(new ReportingListener(responseListener), headers);
        }

        @Override
        public void sendMessage(ReqT message) {
            if(reportContext != null) {
                String details = "Protocol: gRPC" + System.lineSeparator()
                        + "Service/Method: " + method.getFullMethodName() + System.lineSeparator()
                        + "Call Type: " + method.getType() + System.lineSeparator()
                        + "Authority: " + authority + System.lineSeparator()
                        + System.lineSeparator() + "Request Metadata:" + System.lineSeparator()
                        + metadata(requestHeaders)
                        + System.lineSeparator() + "Request:" + System.lineSeparator()
                        + BodyFormatter.format(message, "application/json");
                AllureAttachmentWriter.attachText(reportContext,
                        "%02d - gRPC Request - %s".formatted(sequence, method.getFullMethodName()),
                        details);
            }
            super.sendMessage(message);
        }

        private final class ReportingListener
                extends ForwardingClientCallListener.SimpleForwardingClientCallListener<RespT> {
            private ReportingListener(Listener<RespT> delegate) {
                super(delegate);
            }

            @Override
            public void onHeaders(Metadata headers) {
                responseHeaders = headers;
                super.onHeaders(headers);
            }

            @Override
            public void onMessage(RespT message) {
                responseBody = BodyFormatter.format(message, "application/json");
                super.onMessage(message);
            }

            @Override
            public void onClose(Status status, Metadata trailers) {
                if(reportContext != null) {
                    long durationMillis = (System.nanoTime() - startedNanos) / 1_000_000;
                    String details = "Status: " + status.getCode()
                            + (status.getDescription() == null ? "" : " - " + status.getDescription())
                            + System.lineSeparator() + "Duration: " + durationMillis + " ms"
                            + System.lineSeparator() + System.lineSeparator()
                            + "Response Metadata:" + System.lineSeparator()
                            + metadata(responseHeaders)
                            + System.lineSeparator() + "Trailing Metadata:" + System.lineSeparator()
                            + metadata(trailers)
                            + System.lineSeparator() + "Response:" + System.lineSeparator()
                            + responseBody;
                    AllureAttachmentWriter.attachText(reportContext,
                            "%02d - gRPC Response - %s - %s".formatted(
                                    sequence, status.getCode(), method.getFullMethodName()),
                            details);
                }
                super.onClose(status, trailers);
            }
        }
    }

    private static String metadata(Metadata metadata) {
        if(metadata == null || metadata.keys().isEmpty()) {
            return "<none>" + System.lineSeparator();
        }
        Set<String> masked = ReportConfig.maskedHeaders();
        StringBuilder result = new StringBuilder();
        for(String keyName : metadata.keys()) {
            result.append(keyName).append(": ");
            if(masked.contains(keyName)) {
                result.append(MASK);
            } else if(keyName.endsWith(Metadata.BINARY_HEADER_SUFFIX)) {
                result.append("<binary>");
            } else {
                Metadata.Key<String> key = Metadata.Key.of(keyName, Metadata.ASCII_STRING_MARSHALLER);
                Iterable<String> values = metadata.getAll(key);
                result.append(values == null ? "" : String.join(", ", values));
            }
            result.append(System.lineSeparator());
        }
        return result.toString();
    }
}
