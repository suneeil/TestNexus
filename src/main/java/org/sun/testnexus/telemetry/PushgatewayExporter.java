package org.sun.testnexus.telemetry;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.prometheus.client.CollectorRegistry;
import io.prometheus.client.Counter;
import io.prometheus.client.Gauge;
import io.prometheus.client.Histogram;
import io.prometheus.client.exporter.PushGateway;

/**
 * Exports OpenTelemetry metrics to Prometheus Pushgateway for persistent storage.
 *
 * <p>
 * This exporter solves the ephemeral metrics problem for short-lived test processes.
 * When tests complete and the JVM exits, metrics pushed to Pushgateway remain available
 * for historical analysis and trending in Grafana.
 * </p>
 *
 * <b>Configuration via system properties or environment variables
 * (system properties take precedence):</b>
 * <ul>
 *     <li><b>pushgateway.enabled</b> / PUSHGATEWAY_ENABLED - Enable/disable Pushgateway export (default: false)</li>
 *     <li><b>pushgateway.url</b> / PUSHGATEWAY_URL - Pushgateway endpoint (default: http://localhost:9091)</li>
 *     <li><b>pushgateway.job</b> / PUSHGATEWAY_JOB - Job name for grouping metrics (default: test-metrics)</li>
 * </ul>
 *
 * <p>
 * <b>Usage in Maven:</b>
 * <pre>
 * {@code
 * <systemPropertyVariables>
 *     <otel.enabled>true</otel.enabled>
 *     <pushgateway.enabled>true</pushgateway.enabled>
 *     <pushgateway.url>http://localhost:9091</pushgateway.url>
 *     <pushgateway.job>logical-schema-tests</pushgateway.job>
 * </systemPropertyVariables>
 * }
 * </pre>
 * </p>
 *
 * <p>
 * <b>Usage with Environment Variables:</b>
 * <pre>
 * {@code
 * export OTEL_ENABLED=true
 * export PUSHGATEWAY_ENABLED=true
 * export PUSHGATEWAY_URL=http://localhost:9091
 * export PUSHGATEWAY_JOB=logical-schema-tests
 * mvn test
 * }
 * </pre>
 * </p>
 *
 * <b>Architecture:</b><br>
 * This works alongside OTLP export:
 * <ul>
 *     <li>OTLP → Real-time metrics during test execution</li>
 *     <li>Pushgateway → Persistent metrics after test completion</li>
 * </ul>
 *
 * @since 1.8-SNAPSHOT
 */
public class PushgatewayExporter {

    private static final Logger LOGGER =
            Logger.getLogger(PushgatewayExporter.class.getName());

    private final boolean enabled;
    private final String pushgatewayUrl;
    private final String jobName;
    private final CollectorRegistry registry;
    private final PushGateway pushGateway;

    // Prometheus collectors
    private final Map<String, Counter> counters = new HashMap<>();
    private final Map<String, Gauge> gauges = new HashMap<>();
    private final Map<String, Histogram> histograms = new HashMap<>();

    /**
     * Gets configuration value from system property first, then environment variable, then default.
     *
     * @param propertyName system property name (e.g., "pushgateway.url")
     * @param envVarName environment variable name (e.g., "PUSHGATEWAY_URL")
     * @param defaultValue default value if neither is set
     * @return configuration value
     */
    private static String getConfig(
            String propertyName,
            String envVarName,
            String defaultValue) {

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
     * Creates a new PushgatewayExporter with configuration from system properties
     * or environment variables.
     * System properties take precedence over environment variables.
     */
    public PushgatewayExporter() {

        this.enabled = Boolean.parseBoolean(
                getConfig(
                        "pushgateway.enabled",
                        "PUSHGATEWAY_ENABLED",
                        "false"
                )
        );

        this.pushgatewayUrl = getConfig(
                "pushgateway.url",
                "PUSHGATEWAY_URL",
                "http://localhost:9091"
        );

        this.jobName = getConfig(
                "pushgateway.job",
                "PUSHGATEWAY_JOB",
                "test-metrics"
        );

        if (!enabled) {
            LOGGER.info("Pushgateway export is disabled (pushgateway.enabled=false)");
            this.registry = null;
            this.pushGateway = null;
            return;
        }

        try {
            this.registry = new CollectorRegistry();
            this.pushGateway = new PushGateway(new URL(pushgatewayUrl));

            LOGGER.info(String.format(
                    "Pushgateway export enabled: url=%s, job=%s",
                    pushgatewayUrl,
                    jobName
            ));

        } catch (Exception e) {
            LOGGER.log(
                    Level.SEVERE,
                    "Failed to initialize Pushgateway. Export will be disabled.",
                    e
            );

            throw new RuntimeException(
                    "Pushgateway initialization failed",
                    e
            );
        }
    }

    /**
     * Records a counter metric.
     *
     * @param name metric name (without prefix)
     * @param value value to add to counter
     * @param labels label key-value pairs
     */
    public void recordCounter(
            String name,
            double value,
            Map<String, String> labels) {

        if (!enabled) {
            return;
        }

        try {
            Counter counter = getOrCreateCounter(
                    name,
                    "Test counter metric",
                    labels.keySet().toArray(new String[0])
            );

            counter
                    .labels(labels.values().toArray(new String[0]))
                    .inc(value);

        } catch (Exception e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to record counter: " + name,
                    e
            );
        }
    }

    /**
     * Records a gauge metric.
     *
     * @param name metric name (without prefix)
     * @param value current value
     * @param labels label key-value pairs
     */
    public void recordGauge(
            String name,
            double value,
            Map<String, String> labels) {

        if (!enabled) {
            return;
        }

        try {
            Gauge gauge = getOrCreateGauge(
                    name,
                    "Test gauge metric",
                    labels.keySet().toArray(new String[0])
            );

            gauge
                    .labels(labels.values().toArray(new String[0]))
                    .set(value);

        } catch (Exception e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to record gauge: " + name,
                    e
            );
        }
    }

    /**
     * Records a histogram observation.
     *
     * @param name metric name (without prefix)
     * @param value observed value
     * @param labels label key-value pairs
     */
    public void recordHistogram(
            String name,
            double value,
            Map<String, String> labels) {

        if (!enabled) {
            return;
        }

        try {
            Histogram histogram = getOrCreateHistogram(
                    name,
                    "Test histogram metric",
                    labels.keySet().toArray(new String[0])
            );

            histogram
                    .labels(labels.values().toArray(new String[0]))
                    .observe(value);

        } catch (Exception e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to record histogram: " + name,
                    e
            );
        }
    }

    /**
     * Pushes all collected metrics to Pushgateway.
     *
     * <p>
     * This should be called after test execution completes to persist metrics.
     * The method is safe to call multiple times and handles errors gracefully.
     *
     * @return true if push succeeded, false otherwise
     */
    public boolean push() {

        if (!enabled) {
            LOGGER.fine("Pushgateway export disabled, skipping push");
            return false;
        }

        try {
            LOGGER.info(
                    "Pushing metrics to Pushgateway: " + pushgatewayUrl
            );

            pushGateway.push(registry, jobName);

            LOGGER.info(
                    "Successfully pushed metrics to Pushgateway"
            );

            return true;

        } catch (IOException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to push metrics to Pushgateway at "
                            + pushgatewayUrl
                            + ". Metrics will not be persisted. Error: "
                            + e.getMessage(),
                    e
            );

            return false;

        } catch (Exception e) {
            LOGGER.log(
                    Level.SEVERE,
                    "Unexpected error pushing to Pushgateway",
                    e
            );

            return false;
        }
    }

    /**
     * Pushes metrics with custom grouping keys.
     *
     * @param groupingKey additional labels for grouping
     *                    (e.g., environment, test_run_id)
     * @return true if push succeeded, false otherwise
     */
    public boolean pushWithGrouping(
            Map<String, String> groupingKey) {

        if (!enabled) {
            return false;
        }

        try {
            LOGGER.info(
                    "Pushing metrics to Pushgateway with grouping: "
                            + groupingKey
            );

            pushGateway.push(
                    registry,
                    jobName,
                    groupingKey
            );

            LOGGER.info(
                    "Successfully pushed metrics with grouping to Pushgateway"
            );

            return true;

        } catch (IOException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to push metrics to Pushgateway. Error: "
                            + e.getMessage(),
                    e
            );

            return false;
        }
    }

    /**
     * Checks if Pushgateway export is enabled.
     *
     * @return true if enabled, false otherwise
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Gets the configured Pushgateway URL.
     *
     * @return Pushgateway URL
     */
    public String getPushgatewayUrl() {
        return pushgatewayUrl;
    }

    /**
     * Gets the configured job name.
     *
     * @return job name
     */
    public String getJobName() {
        return jobName;
    }

    // Private helper methods

    private Counter getOrCreateCounter(
            String name,
            String help,
            String[] labelNames) {

        return counters.computeIfAbsent(
                name,
                k -> Counter.build()
                        .name(name)
                        .help(help)
                        .labelNames(labelNames)
                        .register(registry)
        );
    }

    private Gauge getOrCreateGauge(
            String name,
            String help,
            String[] labelNames) {

        return gauges.computeIfAbsent(
                name,
                k -> Gauge.build()
                        .name(name)
                        .help(help)
                        .labelNames(labelNames)
                        .register(registry)
        );
    }

    private Histogram getOrCreateHistogram(
            String name,
            String help,
            String[] labelNames) {

        return histograms.computeIfAbsent(
                name,
                k -> Histogram.build()
                        .name(name)
                        .help(help)
                        .labelNames(labelNames)
                        .buckets(
                                1,
                                5,
                                10,
                                25,
                                50,
                                100,
                                250,
                                500,
                                1000,
                                2500,
                                5000,
                                10000
                        ) // Duration buckets in ms
                        .register(registry)
        );
    }
}
