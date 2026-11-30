package org.sun.testnexus.telemetry;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.Meter;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.metrics.OtlpGrpcMetricExporter;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.export.PeriodicMetricReader;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.semconv.ServiceAttributes;

/**
 * Manages OpenTelemetry SDK initialization and lifecycle for test metrics and trace collection.
 * <p>
 * This singleton class initializes the OpenTelemetry SDK with both metrics and tracing support.
 * It provides Meter instances for creating metrics (gauges, counters) and Tracer instances
 * for creating spans in test extensions.
 * <p>
 * Configuration is done via system properties or environment variables (system properties take precedence):
 * <ul>
 *   <li><b>otel.enabled</b> / OTEL_ENABLED - Enable/disable OpenTelemetry (default: false)</li>
 *   <li><b>otel.exporter.otlp.endpoint</b> / OTEL_EXPORTER_OTLP_ENDPOINT - OTLP gRPC endpoint (default: http://localhost:4317)</li>
 *   <li><b>otel.service.name</b> / OTEL_SERVICE_NAME - Service name in metrics/traces (default: testNexus-tests)</li>
 *   <li><b>otel.metric.prefix</b> / OTEL_METRIC_PREFIX - Metric name prefix (default: same as service name)</li>
 *   <li><b>test.environment</b> / TEST_ENVIRONMENT - Environment label (default: local)</li>
 *   <li><b>otel.traces.enabled</b> / OTEL_TRACES_ENABLED - Enable/disable trace export (default: true when otel.enabled=true)</li>
 * </ul>
 *
 * @since 1.7-SNAPSHOT
 */
public class OpenTelemetryManager {

    private static final Logger LOGGER = Logger.getLogger(OpenTelemetryManager.class.getName());
    private static volatile OpenTelemetryManager instance;

    private final OpenTelemetry openTelemetry;
    private final Meter meter;
    private final Tracer tracer;
    private final SdkMeterProvider meterProvider;
    private final SdkTracerProvider tracerProvider;
    private final boolean enabled;
    private final boolean tracesEnabled;

    /**
     * Gets configuration value from system property first, then environment variable, then default.
     * System property format: otel.service.name (dots, lowercase)
     * Environment variable format: OTEL_SERVICE_NAME (underscores, uppercase)
     *
     * @param propertyName system property name (e.g., "otel.service.name")
     * @param envVarName environment variable name (e.g., "OTEL_SERVICE_NAME")
     * @param defaultValue default value if neither is set
     * @return configuration value
     */
    private static String getConfig(String propertyName, String envVarName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value != null) {
            return value;
        }

        value = System.getenv(envVarName);
        if (value != null) {
            return value;
        }

        return defaultValue;
    }

    /**
     * Private constructor for singleton pattern.
     * Initializes OpenTelemetry SDK based on system properties and environment variables.
     * System properties take precedence over environment variables.
     */
    private OpenTelemetryManager() {
        // Check if OTEL is enabled via system property or environment variable
        this.enabled = Boolean.parseBoolean(getConfig("otel.enabled", "OTEL_ENABLED", "false"));
        this.tracesEnabled = Boolean.parseBoolean(getConfig("otel.traces.enabled", "OTEL_TRACES_ENABLED", "true"));

        if (!enabled) {
            LOGGER.info("OpenTelemetry is disabled (otel.enabled=false)");
            this.openTelemetry = OpenTelemetry.noop();
            this.meter = openTelemetry.getMeter("noop");
            this.tracer = openTelemetry.getTracer("noop");
            this.meterProvider = null;
            this.tracerProvider = null;
            return;
        }

        // Initialize with proper exception handling
        OpenTelemetry tempOpenTelemetry;
        Meter tempMeter;
        Tracer tempTracer;
        SdkMeterProvider tempMeterProvider;
        SdkTracerProvider tempTracerProvider;

        try {
            // Get configuration from system properties or environment variables
            String endpoint = getConfig(
                    "otel.exporter.otlp.endpoint",
                    "OTEL_EXPORTER_OTLP_ENDPOINT",
                    "http://localhost:4317"
            );

            String serviceName = getConfig(
                    "otel.service.name",
                    "OTEL_SERVICE_NAME",
                    "testNexus-tests"
            );

            String environment = getConfig(
                    "test.environment",
                    "TEST_ENVIRONMENT",
                    "local"
            );

            LOGGER.info(String.format(
                    "Initializing OpenTelemetry: endpoint=%s, service=%s, env=%s, traces=%s",
                    endpoint, serviceName, environment, tracesEnabled
            ));

            // Create resource with service information
            Resource resource = Resource.getDefault()
                    .merge(Resource.create(Attributes.builder()
                            .put(ServiceAttributes.SERVICE_NAME, serviceName)
                            .put(ServiceAttributes.SERVICE_VERSION, "1.0.0")
                            .put(AttributeKey.stringKey("deployment.environment.name"), environment)
                            .build()));

            // Configure OTLP gRPC Metric Exporter
            OtlpGrpcMetricExporter metricExporter = OtlpGrpcMetricExporter.builder()
                    .setEndpoint(endpoint)
                    // Add authentication headers if needed
                    // .addHeader("Authorization", "Bearer " + System.getenv("OTEL_TOKEN"))
                    .build();

            // Create periodic metric reader (exports every 5 seconds)
            PeriodicMetricReader metricReader = PeriodicMetricReader.builder(metricExporter)
                    .setInterval(Duration.ofSeconds(5))
                    .build();

            // Create meter provider
            tempMeterProvider = SdkMeterProvider.builder()
                    .registerMetricReader(metricReader)
                    .setResource(resource)
                    .build();

            // Configure tracing if enabled
            if (tracesEnabled) {
                // Configure OTLP gRPC Span Exporter for traces
                OtlpGrpcSpanExporter spanExporter = OtlpGrpcSpanExporter.builder()
                        .setEndpoint(endpoint)
                        // Add authentication headers if needed
                        // .addHeader("Authorization", "Bearer " + System.getenv("OTEL_TOKEN"))
                        .build();

                // Create batch span processor (batches spans before export)
                BatchSpanProcessor spanProcessor = BatchSpanProcessor.builder(spanExporter)
                        .build();

                // Create tracer provider
                tempTracerProvider = SdkTracerProvider.builder()
                        .addSpanProcessor(spanProcessor)
                        .setResource(resource)
                        .build();

                LOGGER.info("Trace export enabled - spans will be sent to " + endpoint);
            } else {
                tempTracerProvider = null;
                LOGGER.info("Trace export disabled (otel.traces.enabled=false)");
            }

            // Build OpenTelemetry SDK with metrics and optionally traces
            if (tempTracerProvider != null) {
                tempOpenTelemetry = OpenTelemetrySdk.builder()
                        .setMeterProvider(tempMeterProvider)
                        .setTracerProvider(tempTracerProvider)
                        .buildAndRegisterGlobal();
            } else {
                tempOpenTelemetry = OpenTelemetrySdk.builder()
                        .setMeterProvider(tempMeterProvider)
                        .buildAndRegisterGlobal();
            }

            // Get meter and tracer instances
            // Use metric prefix as meter scope for proper metric naming
            String metricScope = getConfig("otel.metric.prefix", "OTEL_METRIC_PREFIX", serviceName);
            tempMeter = tempOpenTelemetry.getMeter(metricScope);
            tempTracer = tempOpenTelemetry.getTracer(serviceName);

            // Add shutdown hook to flush metrics on JVM exit
            Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));

            LOGGER.info("OpenTelemetry initialized successfully");

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to initialize OpenTelemetry. Metrics and traces will not be available.", e);

            // Graceful degradation - use noop implementation
            tempOpenTelemetry = OpenTelemetry.noop();
            tempMeter = tempOpenTelemetry.getMeter("noop");
            tempTracer = tempOpenTelemetry.getTracer("noop");
            tempMeterProvider = null;
            tempTracerProvider = null;
        }

        // Assign to final fields
        this.openTelemetry = tempOpenTelemetry;
        this.meter = tempMeter;
        this.tracer = tempTracer;
        this.meterProvider = tempMeterProvider;
        this.tracerProvider = tempTracerProvider;
    }

    /**
     * Gets the singleton instance of OpenTelemetryManager.
     * Thread-safe lazy initialization using double-checked locking.
     *
     * @return the singleton instance
     */
    public static OpenTelemetryManager getInstance() {
        if (instance == null) {
            synchronized (OpenTelemetryManager.class) {
                if (instance == null) {
                    instance = new OpenTelemetryManager();
                }
            }
        }
        return instance;
    }

    /**
     * Gets the Meter instance for creating metrics.
     *
     * @return the Meter instance
     */
    public Meter getMeter() {
        return meter;
    }

    /**
     * Gets the Tracer instance for creating spans.
     *
     * @return the Tracer instance
     */
    public Tracer getTracer() {
        return tracer;
    }

    /**
     * Gets the OpenTelemetry instance.
     *
     * @return the OpenTelemetry instance
     */
    public OpenTelemetry getOpenTelemetry() {
        return openTelemetry;
    }

    /**
     * Checks if OpenTelemetry is enabled.
     *
     * @return true if enabled, false otherwise
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Checks if trace export is enabled.
     *
     * @return true if traces are enabled, false otherwise
     */
    public boolean isTracesEnabled() {
        return enabled && tracesEnabled;
    }

    /**
     * Shuts down the OpenTelemetry SDK, flushing any pending metrics and traces.
     * Called automatically by shutdown hook.
     */
    void shutdown() {
        LOGGER.info("Shutting down OpenTelemetry...");

        // Shutdown tracer provider first to flush pending spans
        if (tracerProvider != null) {
            try {
                LOGGER.info("Flushing pending traces...");
                tracerProvider.forceFlush().join(5, TimeUnit.SECONDS);
                tracerProvider.close();
                LOGGER.info("TracerProvider shutdown complete");
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Error during TracerProvider shutdown", e);
            }
        }

        // Shutdown meter provider to flush pending metrics
        if (meterProvider != null) {
            try {
                LOGGER.info("Flushing pending metrics...");
                meterProvider.forceFlush().join(5, TimeUnit.SECONDS);
                meterProvider.close();
                LOGGER.info("MeterProvider shutdown complete");
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Error during MeterProvider shutdown", e);
            }
        }

        LOGGER.info("OpenTelemetry shutdown complete");
    }
}
