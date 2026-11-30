package org.sun.testnexus.grpc;

import io.grpc.Channel;
import io.grpc.ManagedChannel;
import io.grpc.stub.AbstractStub;

import java.util.function.Function;

public class GrpcClientUtil {

    public static <T extends AbstractStub<T>> T createGrpcStubWithCredentials(
            Function<Channel, T> stubFactory,
            ManagedChannel channel,
            String accessToken,
            String headerName,
            Function<String, String> tokenFormatter
    ) {
        T stub = stubFactory.apply(channel);
        return stub.withCallCredentials(new AccessTokenCredentials<>(accessToken, headerName, tokenFormatter));
    }

    public static <T extends AbstractStub<T>> T createGrpcStubWithCredentials(
            Function<Channel, T> stubFactory,
            ManagedChannel channel,
            String accessToken) {
        return createGrpcStubWithCredentials(
                stubFactory,
                channel,
                accessToken,
                "Authorization", token -> "Bearer " + token
        );
    }
}
