package org.sun.testnexus.telemetry;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.LongHistogram;
import io.opentelemetry.api.metrics.Meter;

/**
 * Collects test execution results and records them as OpenTelemetry metrics.
 * <p>
 * This class maintains counters for passed/failed/skipped tests and exposes them
 * as both gauges (current state) and counters (historical tracking). The metrics
 * are automatically exported via OTLP and can be visualized in Prometheus/Grafana.
 * <p>
 * <b>Gauges (current state):</b>
 * <ul>
 *     <li><b>{prefix}_summary_stats_gauge</b> - Test execution summary (passed, failed, success_rate)</li>
 *     <li><b>{prefix}_error_message_metrics_gauge</b> - Error messages from failed tests</li>
 *     <li><b>{prefix}_test_result_gauge</b> - Individual test results</li>
 * </ul>
 * <p>
 * <b>Counters (historical tracking):</b>
 * <ul>
 *     <li><b>{prefix}_test_executions_total</b> - Total test executions (increments on each test run)</li>
 *     <li><b>{prefix}_test_passed_total</b> - Total test passes (increments each time a test passes)</li>
 *     <li><b>{prefix}_test_failed_total</b> - Total test failures (increments each time a test fails)</li>
 *     <li><b>{prefix}_test_skipped_total</b> - Total test skips (increments each time a test is skipped)</li>
 * </ul>
 * <p>
 * <b>Consistent Labels (all metrics):</b>
 * <ul>
 *     <li><b>service_name</b> - Service name from otel.service.name property</li>
 *     <li><b>environment</b> - Environment from test.environment property (dev/qa/prod)</li>
 *     <li><b>test_run_id</b> - Test run identifier for correlating tests (auto-generated or explicit)</li>
 *     <li><b>test_type</b> - Test type detected from JUnit tags (rest/grpc/unknown)</li>
 *     <li><b>test_group</b> - Test group detected from JUnit tags (smoke/regression/unknown)</li>
 *     <li><b>test_bucket</b> - Functional bucket from @TestBucket annotation (unassigned if not set)</li>
 *     <li><b>test_class</b> - Parsed class name</li>
 *     <li><b>test_method</b> - Parsed method name</li>
 *     <li><b>test_name</b> - Full qualified name (ClassName.methodName)</li>
 *     <li><b>result</b> - Test status (passed/failed/skipped)</li>
 *     <li><b>error_type</b> - Exception type (failures only)</li>
 * </ul>
 * <p>
 * <b>JUnit Tag Detection:</b><br>
 * Tests can be tagged with {@code @Tag("rest")}, {@code @Tag("grpc")}, {@code @Tag("smoke")},
 * {@code @Tag("regression")} to automatically set test_type and test_group labels.
 * If no tags are present, labels default to "unknown".
 * <p>
 * Counters enable:
 * <ul>
 *     <li>Daily/weekly execution counts: {@code increase(counter[1d])}</li>
 *     <li>Flaky test detection: tests that increment both passed and failed counters</li>
 *     <li>Historical trending: track how often tests fail over time</li>
 *     <li>Execution rate tracking: {@code rate(counter[5m])}</li>
 *     <li>Filtering by environment, test_type, test_group in Grafana</li>
 * </ul>
 * <p>
 * <b>Metric Naming:</b><br>
 * The metric prefix is applied via the OpenTelemetry Meter instrumentation scope.
 * Configure via system property <b>otel.metric.prefix</b> (default: uses otel.service.name).
 * <p>
 * Example: With {@code otel.metric.prefix=logical_schema_tests}, metrics will be:<br>
 * {@code logical_schema_tests_test_executions_total}<br>
 * {@code logical_schema_tests_test_passed_total}<br>
 * etc.
 *
 * @since 1.8-SNAPSHOT
 */
public class TestMetricsCollector {

    private static final Logger LOGGER =
            Logger.getLogger(TestMetricsCollector.class.getName());

    private final Meter meter;
    private final boolean enabled;

    // Service-level labels (consistent across all metrics)
    private final String serviceName;
    private final String environment;
    private final String testRunId;

    // OpenTelemetry counters for historical tracking
    private final LongCounter testExecutionCounter;
    private final LongCounter testPassedCounter;
    private final LongCounter testFailedCounter;
    private final LongCounter testSkippedCounter;

    // OpenTelemetry histogram for test duration
    private final LongHistogram testDurationHistogram;

    // Counters for session-level aggregation
    private final AtomicInteger passedCount = new AtomicInteger(0);
    private final AtomicInteger failedCount = new AtomicInteger(0);
    private final AtomicInteger skippedCount = new AtomicInteger(0);
    private final AtomicInteger totalCount = new AtomicInteger(0);

    // Store error messages for failed tests
    private final Map<String, String> errorMessages = new ConcurrentHashMap<>();

    // Store individual test results for per-test metrics
    private final Map<String, TestResult> testResults = new ConcurrentHashMap<>();

    // Pushgateway exporter for persistent metrics
    private final PushgatewayExporter pushgatewayExporter;
    private final String metricPrefix;

    /**
     * Gets configuration value from system property first, then environment variable, then default.
     *
     * @param propertyName system property name (e.g., "otel.service.name")
     * @param envVarName   environment variable name (e.g., "OTEL_SERVICE_NAME")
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
     * Creates a new TestMetricsCollector and sets up OpenTelemetry gauges.
     * Initializes the metrics collector with the OpenTelemetry SDK and configures
     * observable gauges for test execution metrics.
     * Configuration can be provided via system properties or environment variables.
     */
    public TestMetricsCollector() {

        OpenTelemetryManager otelManager = OpenTelemetryManager.getInstance();
        this.meter = otelManager.getMeter();
        this.enabled = otelManager.isEnabled();

        // Initialize service-level labels from system properties or environment variables
        this.serviceName = getConfig(
                "otel.service.name",
                "OTEL_SERVICE_NAME",
                "testNexus-tests");

        this.environment = getConfig(
                "test.environment",
                "TEST_ENVIRONMENT",
                "local");

        // Generate unique test run ID (timestamp + random suffix for multiple parallel runs)
        this.testRunId = getConfig(
                "test.run.id",
                "TEST_RUN_ID",
                System.currentTimeMillis() + "-" + Long.toHexString(System.nanoTime()));

        // Initialize metric prefix for Pushgateway
        this.metricPrefix = getConfig(
                "otel.metric.prefix",
                "OTEL_METRIC_PREFIX",
                serviceName);

        // Initialize Pushgateway exporter for persistent metrics
        this.pushgatewayExporter = new PushgatewayExporter();

        if (enabled) {

            // Initialize counters for historical tracking
            // Note: Meter scope (otel.metric.prefix) is applied by OpenTelemetry SDK
            // Note: .setUnit() is omitted to avoid OpenTelemetry inserting unit into metric name
            this.testExecutionCounter = meter.counterBuilder("test_executions_total")
                    .setDescription("Total number of test executions (increments on each test run)")
                    .build();

            this.testPassedCounter = meter.counterBuilder("test_passed_total")
                    .setDescription("Total number of test passes (increments each time a test passes)")
                    .build();

            this.testFailedCounter = meter.counterBuilder("test_failed_total")
                    .setDescription("Total number of test failures (increments each time a test fails)")
                    .build();

            this.testSkippedCounter = meter.counterBuilder("test_skipped_total")
                    .setDescription("Total number of test skips (increments each time a test is skipped)")
                    .build();

            // Initialize histogram for test duration
            // Note: .setUnit() is omitted to avoid OpenTelemetry inserting unit into metric name
            this.testDurationHistogram = meter.histogramBuilder("test_duration_ms")
                    .setDescription("Test execution duration in milliseconds")
                    .ofLongs()
                    .build();

            setupGauges();

        } else {

            // Initialize with null if disabled
            this.testExecutionCounter = null;
            this.testPassedCounter = null;
            this.testFailedCounter = null;
            this.testSkippedCounter = null;
            this.testDurationHistogram = null;
        }
    }

    private void setupGauges() {

        // Create observable gauges that report current values
        // Note: Meter scope (otel.metric.prefix) is applied by OpenTelemetry SDK

        // Summary stats gauge (passed, failed, success_rate) with service-level labels
        meter.gaugeBuilder("summary_stats_gauge")
                .setDescription("Test execution summary statistics")
                .ofLongs()
                .buildWithCallback(measurement -> {

                    measurement.record(
                            passedCount.get(),
                            Attributes.builder()
                                    .put("service_name", serviceName)
                                    .put("environment", environment)
                                    .put("stat_type", "passed")
                                    .build());

                    measurement.record(
                            failedCount.get(),
                            Attributes.builder()
                                    .put("service_name", serviceName)
                                    .put("environment", environment)
                                    .put("stat_type", "failed")
                                    .build());

                    measurement.record(
                            skippedCount.get(),
                            Attributes.builder()
                                    .put("service_name", serviceName)
                                    .put("environment", environment)
                                    .put("stat_type", "skipped")
                                    .build());

                    int total = totalCount.get();

                    if (total > 0) {

                        int successRate =
                                Math.round((float) passedCount.get() / total * 100);

                        measurement.record(
                                successRate,
                                Attributes.builder()
                                        .put("service_name", serviceName)
                                        .put("environment", environment)
                                        .put("stat_type", "success_rate")
                                        .build());
                    }
                });

        // Failed test count gauge (error messages are stored in Jaeger spans, not Prometheus labels)
        meter.gaugeBuilder("failed_tests_gauge")
                .setDescription("Currently failed tests (error details in Jaeger spans)")
                .ofLongs()
                .buildWithCallback(measurement -> {

                    testResults.forEach((testName, result) -> {

                        if ("failed".equals(result.status)) {

                            measurement.record(
                                    1,
                                    Attributes.builder()
                                            .put("service_name", serviceName)
                                            .put("environment", environment)
                                            .put("test_type", result.testType)
                                            .put("test_group", result.testGroup)
                                            .put("test_bucket", result.testBucket)
                                            .put("test_name", testName)
                                            .put("test_class", result.testClass)
                                            .put("test_method", result.testMethod)
                                            .put("result", "failed")
                                            .build());
                        }
                    });
                });

        // Per-test result gauge with consistent labels
        meter.gaugeBuilder("test_result_gauge")
                .setDescription("Individual test execution results with details")
                .ofLongs()
                .buildWithCallback(measurement -> {

                    testResults.forEach((testName, result) -> {

                        measurement.record(
                                1,
                                Attributes.builder()
                                        .put("service_name", serviceName)
                                        .put("environment", environment)
                                        .put("test_type", result.testType)
                                        .put("test_group", result.testGroup)
                                        .put("test_bucket", result.testBucket)
                                        .put("test_name", testName)
                                        .put("test_class", result.testClass)
                                        .put("test_method", result.testMethod)
                                        .put("result", result.status)
                                        .build());
                    });
                });

        LOGGER.info("OpenTelemetry gauges configured (prefix applied via meter scope)");
    }

    /**
     * Records a test pass.
     *
     * @param testName   the fully qualified test name (ClassName.methodName)
     * @param testType   the test type (rest/grpc/unknown)
     * @param testGroup  the test group (smoke/regression/unknown)
     * @param testBucket the functional bucket (from @TestBucket annotation, or "unassigned")
     * @param durationMs test execution duration in milliseconds
     */
    public void recordPass(
            String testName,
            String testType,
            String testGroup,
            String testBucket,
            long durationMs) {

        if (!enabled) return;

        passedCount.incrementAndGet();
        totalCount.incrementAndGet();

        // Store per-test result (for gauge)
        TestResult result =
                new TestResult(testName, "passed", testType, testGroup, testBucket);

        testResults.put(testName, result);

        // Increment counters for historical tracking with consistent labels
        Attributes attributes = Attributes.builder()
                .put("service_name", serviceName)
                .put("environment", environment)
                .put("test_run_id", testRunId)
                .put("test_type", testType)
                .put("test_group", testGroup)
                .put("test_bucket", testBucket)
                .put("test_name", testName)
                .put("test_class", result.testClass)
                .put("test_method", result.testMethod)
                .put("result", "passed")
                .build();

        testExecutionCounter.add(1, attributes);
        testPassedCounter.add(1, attributes);

        // Record duration histogram
        testDurationHistogram.record(durationMs, attributes);

        // Export to Pushgateway for persistent storage
        exportToPushgateway(result, "passed", 0);

        LOGGER.fine("Test passed: " + testName + " (" + durationMs + "ms)");
    }

    /**
     * Records a test failure with error details.
     *
     * @param testName   the fully qualified test name
     * @param error      the throwable that caused the failure
     * @param testType   the test type (rest/grpc/unknown)
     * @param testGroup  the test group (smoke/regression/unknown)
     * @param testBucket the functional bucket (from @TestBucket annotation, or "unassigned")
     * @param durationMs test execution duration in milliseconds
     */
    public void recordFailure(
            String testName,
            Throwable error,
            String testType,
            String testGroup,
            String testBucket,
            long durationMs) {

        if (!enabled) return;

        failedCount.incrementAndGet();
        totalCount.incrementAndGet();

        // Capture error message and stack trace
        String errorMessage = buildErrorMessage(error);
        errorMessages.put(testName, errorMessage);

        // Store per-test result (for gauge)
        TestResult result =
                new TestResult(testName, "failed", testType, testGroup, testBucket);

        testResults.put(testName, result);

        // Increment counters for historical tracking with consistent labels
        Attributes attributes = Attributes.builder()
                .put("service_name", serviceName)
                .put("environment", environment)
                .put("test_run_id", testRunId)
                .put("test_type", testType)
                .put("test_group", testGroup)
                .put("test_bucket", testBucket)
                .put("test_name", testName)
                .put("test_class", result.testClass)
                .put("test_method", result.testMethod)
                .put("result", "failed")
                .put("error_type", error.getClass().getSimpleName())
                .build();

        testExecutionCounter.add(1, attributes);
        testFailedCounter.add(1, attributes);

        // Record duration histogram
        testDurationHistogram.record(durationMs, attributes);

        // Export to Pushgateway for persistent storage
        exportToPushgateway(
                result,
                "failed",
                durationMs,
                error.getClass().getSimpleName());

        LOGGER.fine(
                "Test failed: " + testName + " - " + errorMessage
                        + " (" + durationMs + "ms)");
    }

    /**
     * Records a skipped test.
     *
     * @param testName   the fully qualified test name
     * @param testType   the test type (rest/grpc/unknown)
     * @param testGroup  the test group (smoke/regression/unknown)
     * @param testBucket the functional bucket (from @TestBucket annotation, or "unassigned")
     */
    public void recordSkipped(
            String testName,
            String testType,
            String testGroup,
            String testBucket) {

        if (!enabled) return;

        skippedCount.incrementAndGet();
        totalCount.incrementAndGet();

        // Store per-test result (for gauge)
        TestResult result =
                new TestResult(testName, "skipped", testType, testGroup, testBucket);

        testResults.put(testName, result);

        // Increment counters for historical tracking with consistent labels
        Attributes attributes = Attributes.builder()
                .put("service_name", serviceName)
                .put("environment", environment)
                .put("test_run_id", testRunId)
                .put("test_type", testType)
                .put("test_group", testGroup)
                .put("test_bucket", testBucket)
                .put("test_name", testName)
                .put("test_class", result.testClass)
                .put("test_method", result.testMethod)
                .put("result", "skipped")
                .build();

        testExecutionCounter.add(1, attributes);
        testSkippedCounter.add(1, attributes);

        // Duration is 0 for skipped tests
        testDurationHistogram.record(0, attributes);

        // Export to Pushgateway for persistent storage
        exportToPushgateway(result, "skipped", 0);

        LOGGER.fine("Test skipped: " + testName);
    }

    /**
     * Gets the current metrics summary.
     *
     * @return a MetricsSummary object with current counts and success rate
     */
    public MetricsSummary getSummary() {

        return new MetricsSummary(
                totalCount.get(),
                passedCount.get(),
                failedCount.get(),
                skippedCount.get(),
                totalCount.get() > 0
                        ? Math.round((float) passedCount.get() / totalCount.get() * 100)
                        : 0
        );
    }

    /**
     * Resets all counters and error messages.
     * Useful for test isolation or between test runs.
     */
    public void reset() {

        passedCount.set(0);
        failedCount.set(0);
        skippedCount.set(0);
        totalCount.set(0);
        errorMessages.clear();
        testResults.clear();
    }

    private String buildErrorMessage(Throwable error) {

        StringBuilder sb = new StringBuilder();

        // Add exception type and message
        sb.append(error.getClass().getSimpleName())
                .append(": ")
                .append(error.getMessage() != null
                        ? error.getMessage()
                        : "No message")
                .append("\n");

        // Add stack trace (first 5 lines)
        StackTraceElement[] stackTrace = error.getStackTrace();
        int linesToInclude = Math.min(5, stackTrace.length);

        for (int i = 0; i < linesToInclude; i++) {
            sb.append("  at ")
                    .append(stackTrace[i].toString())
                    .append("\n");
        }

        return sb.toString();
    }

    private String truncate(String str, int maxLength) {

        if (str == null) return "";

        return str.length() > maxLength
                ? str.substring(0, maxLength)
                : str;
    }

    private void exportToPushgateway(TestResult result, String status, long durationMs) {
        exportToPushgateway(result, status, durationMs, null);
    }
/**
 * Exports metrics for a single test to Pushgateway.
 * This is called for each test result to record metrics individually.
 *
 * @param result     the test result
 * @param status     the test status (passed/failed/skipped)
 * @param durationMs test duration in milliseconds
 *
 */
private void exportToPushgateway(
        TestResult result,
        String status,
        long durationMs,
        String errorType) {

    if (!pushgatewayExporter.isEnabled()) {
        return;
    }

    try {
        // Build label map
        Map<String, String> labels = new HashMap<>();
        labels.put("service_name", serviceName);
        labels.put("environment", environment);
        labels.put("test_run_id", testRunId);
        labels.put("test_type", result.testType);
        labels.put("test_group", result.testGroup);
        labels.put("test_bucket", result.testBucket);
        labels.put("test_name", result.testName);
        labels.put("test_class", result.testClass);
        labels.put("test_method", result.testMethod);
        labels.put("result", status);

        if (errorType != null) {
            labels.put("error_type", errorType);
        }

        // Record counters
        pushgatewayExporter.recordCounter(
                metricPrefix + "_test_executions_total",
                1.0,
                labels
        );

        if ("passed".equals(status)) {
            pushgatewayExporter.recordCounter(
                    metricPrefix + "_test_passed_total",
                    1.0,
                    labels
            );
        } else if ("failed".equals(status)) {
            pushgatewayExporter.recordCounter(
                    metricPrefix + "_test_failed_total",
                    1.0,
                    labels
            );
        } else if ("skipped".equals(status)) {
            pushgatewayExporter.recordCounter(
                    metricPrefix + "_test_skipped_total",
                    1.0,
                    labels
            );
        }

        // Record duration histogram
        pushgatewayExporter.recordHistogram(
                metricPrefix + "_test_duration_ms",
                (double) durationMs,
                labels
        );

    } catch (Exception e) {
        LOGGER.log(
                Level.WARNING,
                "Failed to export metrics to Pushgateway for test: "
                        + result.testName,
                e
        );
    }
}

    /**
     * Pushes all collected metrics to Pushgateway.
     * This should be called after all tests complete to ensure metrics are persisted.
     *
     * @return true if push succeeded, false otherwise
     */
    public boolean pushToPushgateway() {

        if (!pushgatewayExporter.isEnabled()) {
            LOGGER.fine("Pushgateway export is disabled");
            return false;
        }

        try {
            // Push with grouping keys for better organization
            Map<String, String> groupingKey = new HashMap<>();
            groupingKey.put("service", serviceName);
            groupingKey.put("environment", environment);
            groupingKey.put("run_id", testRunId);

            boolean success =
                    pushgatewayExporter.pushWithGrouping(groupingKey);

            if (success) {
                LOGGER.info(String.format(
                        "Successfully pushed test metrics to Pushgateway: %s (service=%s, env=%s, run=%s)",
                        pushgatewayExporter.getPushgatewayUrl(),
                        serviceName,
                        environment,
                        testRunId
                ));
            }

            return success;

        } catch (Exception e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to push metrics to Pushgateway",
                    e
            );
            return false;
        }
    }

    /**
     * Immutable snapshot of test metrics at a point in time.
     */
    public static class MetricsSummary {

        public final int total;
        public final int passed;
        public final int failed;
        public final int skipped;
        public final int successRate;

        public MetricsSummary(
                int total,
                int passed,
                int failed,
                int skipped,
                int successRate) {

            this.total = total;
            this.passed = passed;
            this.failed = failed;
            this.skipped = skipped;
            this.successRate = successRate;
        }

        @Override
        public String toString() {
            return String.format(
                    "Total: %d, Passed: %d, Failed: %d, Skipped: %d, Success Rate: %d%%",
                    total,
                    passed,
                    failed,
                    skipped,
                    successRate
            );
        }
    }

    /**
     * Represents an individual test result with parsed class and method names.
     */
    private static class TestResult {

        public final String testName;
        public final String testClass;
        public final String testMethod;
        public final String status;
        public final String testType;
        public final String testGroup;
        public final String testBucket;

        public TestResult(
                String testName,
                String status,
                String testType,
                String testGroup,
                String testBucket) {

            this.testName = testName;
            this.status = status;
            this.testType = testType;
            this.testGroup = testGroup;
            this.testBucket = testBucket;

            // Parse ClassName.methodName format
            int dotIndex = testName.lastIndexOf('.');

            if (dotIndex > 0 && dotIndex < testName.length() - 1) {
                this.testClass = testName.substring(0, dotIndex);
                this.testMethod = testName.substring(dotIndex + 1);
            } else {
                // Fallback if format is unexpected
                this.testClass = "Unknown";
                this.testMethod = testName;
            }
        }
    }
}
