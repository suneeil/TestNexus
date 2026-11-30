package org.sun.testnexus.grpc;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;


import io.grpc.Channel;
import io.grpc.ClientInterceptor;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import org.sun.testnexus.report.GrpcReports;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manages the gRPC channel for communication with a gRPC server.
 *
 * This class provides methods to obtain a managed gRPC channel for each thread,
 * ensuring thread safety and proper handling in parallel execution environments.
 */
public class GrpcChannelManager {

    private static final Logger logger =
            LoggerFactory.getLogger(GrpcChannelManager.class);

    // Map to store channels per thread
    private static final ConcurrentMap<Long, ManagedChannel> channelMap =
            new ConcurrentHashMap<>();

    // Register a single shutdown hook to clean up all channels on JVM exit
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.debug("Shutting down all gRPC channels...");
            shutdownAllChannels();
        }, "grpc-channel-shutdown-hook"));
    }

    // Private constructor to prevent instantiation
    private GrpcChannelManager() {
    }

    /**
     * Gets a managed gRPC channel for communication with the specified gRPC server.
     *
     * @param grpcHost          The host of the gRPC server.
     * @param port              The port of the gRPC server.
     * @param isSecure          Indicates whether the connection should be secure.
     * @param accessToken       The access token to be added to the request metadata.
     * @param clientInterceptor An optional client interceptor.
     * @return A gRPC channel for communication.
     */
    public static Channel getChannel(
            final String grpcHost,
            final int port,
            final boolean isSecure,
            final String accessToken,
            ClientInterceptor clientInterceptor) {

        long threadId = Thread.currentThread().getId();

        // Get or create a ManagedChannel for the current thread
        ManagedChannel channel = channelMap.computeIfAbsent(threadId, id -> {
            ManagedChannel newChannel =
                    createManagedChannel(grpcHost, port, isSecure);

            logger.debug(
                    "Created new gRPC channel for thread {} to {}:{}",
                    threadId,
                    grpcHost,
                    port);

            return newChannel;
        });

        // Create metadata with access token
        Metadata metadata = createMetadataWithAccessToken(accessToken);

        // Attach authentication and Allure reporting to every channel. The
        // reporting interceptor resolves the active test/fixture context when
        // each RPC starts, so the cached channel remains safe for parallel use.
        Channel reportingChannel = ClientInterceptors.intercept(
                channel,
                MetadataUtils.newAttachHeadersInterceptor(metadata),
                GrpcReports.clientInterceptor());

        // Preserve the consumer-provided interceptor when one is supplied.
        return clientInterceptor == null
                ? reportingChannel
                : ClientInterceptors.intercept(reportingChannel, clientInterceptor);
    }

    /**
     * Creates a managed gRPC channel for communication with a gRPC server.
     *
     * @param grpcHost The host of the gRPC server.
     * @param port     The port of the gRPC server.
     * @param isSecure Indicates whether the connection should be secure.
     * @return A managed gRPC channel for communication.
     */
    private static ManagedChannel createManagedChannel(
            final String grpcHost,
            final int port,
            final boolean isSecure) {

        ManagedChannelBuilder<?> managedChannelBuilder =
                ManagedChannelBuilder.forAddress(grpcHost, port);

        if (isSecure) {
            return managedChannelBuilder.useTransportSecurity().build();
        } else {
            return managedChannelBuilder.usePlaintext().build();
        }
    }

    /**
     * Shuts down a gRPC channel if it is not already shut down.
     *
     * @param channel The gRPC channel to be shut down.
     */
    private static void shutdownChannel(ManagedChannel channel) {
        if (channel != null && !channel.isShutdown()) {
            channel.shutdown();
        }
    }

    /**
     * Creates metadata with the provided access token.
     *
     * @param accessToken The access token to be added to the request metadata.
     * @return Metadata object with the Authorization header.
     */
    private static Metadata createMetadataWithAccessToken(
            final String accessToken) {

        Metadata metadata = new Metadata();

        if (accessToken != null && !accessToken.isEmpty()) {
            metadata.put(
                    Metadata.Key.of(
                            "Authorization",
                            Metadata.ASCII_STRING_MARSHALLER),
                    "Bearer " + accessToken);
        }

        return metadata;
    }

    /**
     * Closes all channels. This method can be called to clean up all channels,
     * e.g., at the end of the test suite.
     */
    public static void shutdownAllChannels() {
        for (ManagedChannel channel : channelMap.values()) {
            shutdownChannel(channel);
        }

        channelMap.clear();
    }
}
