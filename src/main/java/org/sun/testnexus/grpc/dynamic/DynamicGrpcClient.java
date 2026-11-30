package org.sun.testnexus.grpc.dynamic;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sun.testnexus.report.AllureGrpcClientInterceptor;
import org.sun.testnexus.report.GrpcReports;

import com.google.protobuf.DescriptorProtos.FileDescriptorProto;
import com.google.protobuf.DescriptorProtos.FileDescriptorSet;
import com.google.protobuf.Descriptors.Descriptor;
import com.google.protobuf.Descriptors.DescriptorValidationException;
import com.google.protobuf.Descriptors.FileDescriptor;
import com.google.protobuf.Descriptors.MethodDescriptor;
import com.google.protobuf.Descriptors.ServiceDescriptor;
import com.google.protobuf.DynamicMessage;
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.util.JsonFormat;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientInterceptor;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.MetadataUtils;

/**
 * A dynamic gRPC client that uses a protoset file to interact with any gRPC
 * service without requiring compiled protobuf bindings.
 *
 * <p>This client enables schema-driven testing where you can invoke gRPC methods
 * using JSON strings without generating Java protobuf classes. It loads service
 * definitions from a protoset file at runtime and uses DynamicMessage for marshalling.
 *
 * <p><b>⚠ THREAD SAFETY WARNING:</b> This class is <b>NOT THREAD-SAFE</b>.
 * <ul>
 *     <li><b>DO NOT</b> share instances across threads in parallel test execution</li>
 *     <li><b>DO NOT</b> store instances in static fields accessed by multiple threads</li>
 *     <li><b>DO</b> create a new instance per test method when running tests in parallel</li>
 *     <li><b>DO</b> use instance-level fields (not static) for parallel execution</li>
 * </ul>
 *
 * <p><b>Parallel Execution - Correct Pattern:</b>
 * <pre>
 * &#64;Execution(ExecutionMode.CONCURRENT)
 * public class MyTest {
 *
 *     &#64;Test
 *     void test1() throws Exception {
 *         // Each test creates its own instance - SAFE ✅
 *         try (DynamicGrpcClient client = new DynamicGrpcClient(...)) {
 *             client.request("Method", "{}");
 *         }
 *     }
 *
 *     &#64;Test
 *     void test2() throws Exception {
 *         // Separate instance - fully isolated ✅
 *         try (DynamicGrpcClient client = new DynamicGrpcClient(...)) {
 *             client.request("Method", "{}");
 *         }
 *     }
 * }
 * </pre>
 *
 * <p><b>Parallel Execution - INCORRECT Pattern:</b>
 * <pre>
 * &#64;Execution(ExecutionMode.CONCURRENT)
 * public class MyTest {
 *     private static DynamicGrpcClient sharedClient; // ❌ UNSAFE!
 *
 *     &#64;BeforeAll
 *     static void setup() {
 *         sharedClient = new DynamicGrpcClient(...); // ❌ Shared across threads
 *     }
 *
 *     &#64;Test
 *     void test1() {
 *         sharedClient.request("Method1", "{}"); // ❌ RACE CONDITION!
 *     }
 *
 *     &#64;Test
 *     void test2() {
 *         sharedClient.request("Method2", "{}"); // ❌ RACE CONDITION!
 *     }
 * }
 * </pre>
 *
 * <p><b>Basic Usage Example:</b>
 * <pre>
 * try (DynamicGrpcClient client = new DynamicGrpcClient(
 *         "my-service.example.com", 9090, true,
 *         "mypackage.MyService",
 *         "service.protoset")) {
 *
 *     String response = client.request("MyMethod", "{\"key\":\"value\"}", 30);
 *     System.out.println("Response: " + response);
 * }
 * </pre>
 *
 * <p><b>Allure Integration:</b> Annotate the test class with {@code @GrpcReport}.
 * Every request made by this client is then attached to the active Allure test
 * or fixture automatically. Additional interceptors can still be supplied:
 * <pre>
 * DynamicGrpcClient client = new DynamicGrpcClient(
 *         host, port, useTls, serviceName, protosetPath, false, token, customInterceptor);
 * </pre>
 *
 * @see org.sun.testnexus.grpc.GrpcChannelManager for thread-safe typed stub approach
 */
public class DynamicGrpcClient implements Closeable {

    private static final Logger log =
            LoggerFactory.getLogger(DynamicGrpcClient.class);

    private static final long DEFAULT_TIMEOUT_SECONDS = 60;

    // ⚠ Thread Safety: These fields are NOT synchronized
    // Do NOT share instances across threads in parallel execution
    private final String host;
    private final int port;
    private final boolean useTls;
    private final String serviceName;
    private final boolean preservingProtoFieldName;
    private final String defaultToken;
    private final ClientInterceptor[] interceptors;

    private ServiceDescriptor serviceDescriptor;
    private ManagedChannel channel; // ⚠ NOT THREAD-SAFE - one instance per thread required

    // -------------------------------------------------------------------------
    // Construction
    // -------------------------------------------------------------------------

    /**
     * Creates a dynamic gRPC client with plaintext connection (no TLS).
     *
     * @param host         The gRPC server host
     * @param port         The gRPC server port
     * @param serviceName  Fully-qualified service name (e.g., "mypackage.MyService")
     * @param protosetPath Path to the protoset file
     * @throws IOException If protoset file cannot be read
     * @throws DescriptorValidationException If service definition is invalid
     */
    public DynamicGrpcClient(
            String host,
            int port,
            String serviceName,
            String protosetPath)
            throws IOException, DescriptorValidationException {

        this(
                host,
                port,
                false,
                serviceName,
                protosetPath,
                false,
                null);
    }

    /**
     * Creates a dynamic gRPC client with TLS configuration.
     *
     * @param host         The gRPC server host
     * @param port         The gRPC server port
     * @param useTls       Whether to use TLS for secure connection
     * @param serviceName  Fully-qualified service name (e.g., "mypackage.MyService")
     * @param protosetPath Path to the protoset file
     * @throws IOException If protoset file cannot be read
     * @throws DescriptorValidationException If service definition is invalid
     */
    public DynamicGrpcClient(
            String host,
            int port,
            boolean useTls,
            String serviceName,
            String protosetPath)
            throws IOException, DescriptorValidationException {

        this(
                host,
                port,
                useTls,
                serviceName,
                protosetPath,
                false,
                null);
    }

    /**
     * Creates a dynamic gRPC client with full configuration.
     *
     * <p><b>⚠ Thread Safety:</b> This instance is NOT thread-safe. Create one instance
     * per test thread when running tests in parallel. Do NOT share across threads.
     *
     * @param host                     The gRPC server host
     * @param port                     The gRPC server port
     * @param useTls                   Whether to use TLS for secure connection
     * @param serviceName              Fully-qualified service name (e.g., "mypackage.MyService")
     * @param protosetPath             Path to the protoset file
     * @param preservingProtoFieldName Whether to preserve proto field names in JSON
     *                                 (default: false = camelCase)
     * @param defaultToken             Default bearer token for authentication
     *                                 (can be overridden per request)
     * @param interceptors             Optional client interceptors (e.g., for logging, reporting)
     * @throws IOException If protoset file cannot be read
     * @throws DescriptorValidationException If service definition is invalid
     */
    public DynamicGrpcClient(
            String host,
            int port,
            boolean useTls,
            String serviceName,
            String protosetPath,
            boolean preservingProtoFieldName,
            String defaultToken,
            ClientInterceptor... interceptors)
            throws IOException, DescriptorValidationException {

        this.host = host;
        this.port = port;
        this.useTls = useTls;
        this.serviceName = serviceName;
        this.preservingProtoFieldName = preservingProtoFieldName;
        this.defaultToken = defaultToken;
        this.interceptors = interceptors;

        loadProtoset(protosetPath);
        openChannel();
    }

    // -------------------------------------------------------------------------
    // Protoset loading
    // -------------------------------------------------------------------------

    private void loadProtoset(String protosetPath)
            throws IOException, DescriptorValidationException {

        byte[] raw = Files.readAllBytes(Paths.get(protosetPath));
        FileDescriptorSet fds = FileDescriptorSet.parseFrom(raw);

        Map<String, FileDescriptorProto> protoByName = new LinkedHashMap<>();

        for (FileDescriptorProto fdp : fds.getFileList()) {
            protoByName.put(fdp.getName(), fdp);
        }

        Map<String, FileDescriptor> built = new LinkedHashMap<>();

        for (FileDescriptorProto fdp : fds.getFileList()) {
            buildDescriptor(fdp, protoByName, built);
        }

        FileDescriptor[] loadedDescriptors =
                built.values().toArray(new FileDescriptor[0]);

        for (FileDescriptor fd : loadedDescriptors) {
            for (ServiceDescriptor sd : fd.getServices()) {
                if (sd.getFullName().equals(serviceName)) {
                    this.serviceDescriptor = sd;
                    return;
                }
            }
        }

        throw new IllegalArgumentException(
                "Service '" + serviceName + "' not found in protoset '" + protosetPath + "'.");
    }

    private void buildDescriptor(
            FileDescriptorProto fdp,
            Map<String, FileDescriptorProto> protoByName,
            Map<String, FileDescriptor> built)
            throws DescriptorValidationException {

        if (built.containsKey(fdp.getName())) {
            return;
        }

        List<FileDescriptor> deps = new ArrayList<>();

        for (String dep : fdp.getDependencyList()) {
            FileDescriptorProto depProto = protoByName.get(dep);

            if (depProto != null) {
                buildDescriptor(depProto, protoByName, built);
                deps.add(built.get(dep));
            }
        }

        FileDescriptor fd = FileDescriptor.buildFrom(
                fdp,
                deps.toArray(new FileDescriptor[0]));

        built.put(fdp.getName(), fd);
    }

    // -------------------------------------------------------------------------
    // Channel lifecycle
    // -------------------------------------------------------------------------

    /**
     * Opens the managed channel to the gRPC server.
     * This is automatically called in the constructor.
     * Only call this manually if you previously called closeChannel().
     */
    private void openChannel() {

        if (channel != null && !channel.isShutdown()) {
            log.warn("Channel is already open. Skipping openChannel().");
            return;
        }

        ManagedChannelBuilder<?> builder = ManagedChannelBuilder
                .forAddress(host, port)
                .defaultServiceConfig(retryPolicy())
                .enableRetry();

        if (useTls) {
            builder.useTransportSecurity();
        } else {
            builder.usePlaintext();
        }

        // Resolve the active Allure test/fixture when each RPC starts. Installing
        // the interceptor on the builder keeps this field a ManagedChannel, so
        // this client continues to own and shut down the underlying connection.
        builder.intercept(GrpcReports.clientInterceptor());

        int customInterceptorCount = 0;
        if (interceptors != null) {
            for (ClientInterceptor interceptor : interceptors) {
                // Reporting is installed automatically; ignore an explicitly
                // supplied Allure interceptor to avoid duplicate attachments.
                if (interceptor != null
                        && !(interceptor instanceof AllureGrpcClientInterceptor)) {
                    builder.intercept(interceptor);
                    customInterceptorCount++;
                }
            }
        }

        this.channel = builder.build();

        if (customInterceptorCount > 0) {
            log.info(
                    "Channel opened to {}:{} (TLS: {}) with {} interceptor(s)",
                    host,
                    port,
                    useTls,
                    customInterceptorCount);
        } else {
            log.info(
                    "Channel opened to {}:{} (TLS: {})",
                    host,
                    port,
                    useTls);
        }
    }

    private Map<String, Object> retryPolicy() {

        Map<String, Object> retryPolicy = new HashMap<>();

        retryPolicy.put("maxAttempts", 2.0);
        retryPolicy.put("initialBackoff", "0.1s");
        retryPolicy.put("maxBackoff", "1s");
        retryPolicy.put("backoffMultiplier", 2.0);
        retryPolicy.put("retryableStatusCodes", List.of("UNAVAILABLE"));

        Map<String, Object> methodConfig = new HashMap<>();
        methodConfig.put("name", List.of(Map.of()));
        methodConfig.put("retryPolicy", retryPolicy);

        Map<String, Object> serviceConfig = new HashMap<>();
        serviceConfig.put("methodConfig", List.of(methodConfig));

        return serviceConfig;
    }
    /**
     * Closes the managed channel and releases resources.
     * This is automatically called when used in try-with-resources.
     */
    public void closeChannel() {
        if (channel != null && !channel.isShutdown()) {
            log.info("Shutting down channel to {}:{}", host, port);
            channel.shutdown();
            try {
                if (!channel.awaitTermination(5, TimeUnit.SECONDS)) {
                    log.warn("Channel did not terminate gracefully, forcing shutdown");
                    channel.shutdownNow();
                }
            } catch (InterruptedException e) {
                log.warn("Channel shutdown interrupted", e);
                Thread.currentThread().interrupt();
            }

            channel = null;
        }
    }

    @Override
    public void close() {
        closeChannel();
    }

// -------------------------------------------------------------------------
// RPC invocation
// -------------------------------------------------------------------------

    /**
     * Invoke a unary RPC method dynamically with default timeout.
     *
     * @param methodName  Name of the RPC method (e.g., "ListStages")
     * @param requestJson JSON string for the request message
     * @return JSON string of the response message
     * @throws Exception If the RPC call fails or times out
     */
    public String request(String methodName, String requestJson) throws Exception {
        return request(methodName, requestJson, null, DEFAULT_TIMEOUT_SECONDS);
    }

    /**
     * Invoke a unary RPC method dynamically with custom token.
     *
     * @param methodName  Name of the RPC method (e.g., "ListStages")
     * @param requestJson JSON string for the request message
     * @param token       Bearer token (overrides default; may be null)
     * @return JSON string of the response message
     * @throws Exception If the RPC call fails or times out
     */
    public String request(String methodName, String requestJson, String token) throws Exception {
        return request(methodName, requestJson, token, DEFAULT_TIMEOUT_SECONDS);
    }

    /**
     * Invoke a unary RPC method dynamically with full configuration.
     *
     * <p><b>⚠ Thread Safety:</b> This method is NOT thread-safe when called on
     * the same instance from multiple threads. Each test thread must use its own
     * instance of DynamicGrpcClient for parallel execution.
     *
     * @param methodName     Name of the RPC method (e.g., "ListStages")
     * @param requestJson    JSON string for the request message
     * @param token          Bearer token (overrides default; may be null)
     * @param timeoutSeconds Timeout for the RPC call in seconds
     * @return JSON string of the response message
     * @throws Exception If the RPC call fails or times out
     */
    public String request(
            String methodName,
            String requestJson,
            String token,
            long timeoutSeconds)
            throws Exception {

        if (channel == null || channel.isShutdown()) {
            throw new IllegalStateException("Channel is not open or has been shut down.");
        }

        log.debug("Invoking method: {}.{}", serviceName, methodName);

        io.grpc.MethodDescriptor<DynamicMessage, DynamicMessage> grpcMethodDescriptor =
                buildMethodDescriptor(methodName);

        DynamicMessage requestMessage = buildRequestMessage(methodName, requestJson);

        Metadata headers = new Metadata();
        String effectiveToken = token != null ? token : defaultToken;

        if (effectiveToken != null) {
            headers.put(
                    Metadata.Key.of(
                            "authorization",
                            Metadata.ASCII_STRING_MARSHALLER),
                    "Bearer " + effectiveToken);

            headers.put(
                    Metadata.Key.of(
                            "x-user-id",
                            Metadata.ASCII_STRING_MARSHALLER),
                    effectiveToken);
        }

        Channel interceptedChannel = ClientInterceptors.intercept(
                channel,
                MetadataUtils.newAttachHeadersInterceptor(headers));

        CallOptions callOptions = CallOptions.DEFAULT
                .withDeadlineAfter(timeoutSeconds, TimeUnit.SECONDS);

        DynamicMessage response = ClientCalls.blockingUnaryCall(
                interceptedChannel,
                grpcMethodDescriptor,
                callOptions,
                requestMessage);

        JsonFormat.Printer printer = preservingProtoFieldName
                ? JsonFormat.printer().preservingProtoFieldNames()
                : JsonFormat.printer();

        return printer.print(response);
    }

// -------------------------------------------------------------------------
// Helpers
// -------------------------------------------------------------------------

    private io.grpc.MethodDescriptor<DynamicMessage, DynamicMessage> buildMethodDescriptor(
            String methodName) {

        MethodDescriptor md = findMethod(methodName);
        Descriptor inputType = md.getInputType();
        Descriptor outputType = md.getOutputType();

        return io.grpc.MethodDescriptor
                .<DynamicMessage, DynamicMessage>newBuilder()
                .setType(io.grpc.MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(serviceName + "/" + methodName)
                .setRequestMarshaller(new DynamicMessageMarshaller(inputType))
                .setResponseMarshaller(new DynamicMessageMarshaller(outputType))
                .build();
    }

    private MethodDescriptor findMethod(String methodName) {
        for (MethodDescriptor md : serviceDescriptor.getMethods()) {
            if (md.getName().equals(methodName)) {
                return md;
            }
        }

        throw new IllegalArgumentException(
                "Method '" + methodName + "' not found in service '" + serviceName + "'.");
    }

    private DynamicMessage buildRequestMessage(String methodName, String json)
            throws InvalidProtocolBufferException {

        Descriptor inputType = findMethod(methodName).getInputType();
        DynamicMessage.Builder builder = DynamicMessage.newBuilder(inputType);

        JsonFormat.parser()
                .ignoringUnknownFields()
                .merge(json, builder);

        return builder.build();
    }

// ── Marshaller ─────────────────────────────────────────────────────────────

    private static class DynamicMessageMarshaller
            implements io.grpc.MethodDescriptor.Marshaller<DynamicMessage> {

        private final Descriptor descriptor;

        DynamicMessageMarshaller(Descriptor descriptor) {
            this.descriptor = descriptor;
        }

        @Override
        public InputStream stream(DynamicMessage value) {
            return new ByteArrayInputStream(value.toByteArray());
        }

        @Override
        public DynamicMessage parse(InputStream stream) {
            try {
                return DynamicMessage.parseFrom(descriptor, stream);
            } catch (IOException e) {
                throw new RuntimeException("Failed to parse response message", e);
            }
        }
    }


}
