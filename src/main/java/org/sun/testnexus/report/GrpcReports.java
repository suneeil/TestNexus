package org.sun.testnexus.report;

import io.grpc.Channel;
import io.grpc.ClientInterceptor;
import io.grpc.ClientInterceptors;

import java.util.Objects;

/** Entry points for reporting calls made through consumer-owned gRPC channels. */
public final class GrpcReports {
    private static final ClientInterceptor INTERCEPTOR = new AllureGrpcClientInterceptor();

    private GrpcReports() {
    }

    public static ClientInterceptor clientInterceptor() {
        return INTERCEPTOR;
    }

    /**
     * Returns a reporting view of an existing channel. The returned view does not
     * own and will never shut down the supplied channel.
     */
    public static Channel instrument(Channel channel) {
        return ClientInterceptors.intercept(
                Objects.requireNonNull(channel, "channel"), INTERCEPTOR);
    }
}
