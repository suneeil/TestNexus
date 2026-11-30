package org.sun.testnexus.telemetry;


import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * JUnit 5 Extension that automatically captures test execution results
 * and sends metrics to OpenTelemetry.
 * <p>
 * This extension implements multiple JUnit 5 lifecycle callbacks to track test execution:
 * <ul>
 *     <li>{@link BeforeAllCallback} - Logs test suite start</li>
 *     <li>{@link AfterAllCallback} - Logs test suite completion and metrics summary</li>
 *     <li>{@link BeforeEachCallback} - Creates spans for test tracing</li>
 *     <li>{@link AfterEachCallback} - Ends spans after test completion</li>
 *     <li>{@link TestWatcher} - Captures test outcomes (pass/fail/skip/abort)</li>
 * </ul>
 * <p>
 * The extension is non-intrusive and requires zero code changes to existing tests.
 * Tests run normally, and metrics are collected in the background.
 * If OpenTelemetry is disabled (otel.enabled=false), the extension is effectively a no-op.
 * <p>
 * <b>JUnit Tag Detection:</b><br>
 * The extension automatically detects JUnit tags to categorize tests:
 * <ul>
 *     <li><b>test_type</b>: {@code @Tag("rest")} or {@code @Tag("grpc")}</li>
 *     <li><b>test_group</b>: {@code @Tag("smoke")}, {@code @Tag("regression")},
 *     {@code @Tag("integration")}, or {@code @Tag("unit")}</li>
 * </ul>
 * If no tags are present, labels default to "unknown".
 * <p>
 * <b>@TestBucket Annotation:</b><br>
 * The extension detects {@code @TestBucket("bucket_name")} annotation for functional categorization:
 * <ul>
 *     <li>Can be applied at class level (applies to all tests in the class)</li>
 *     <li>Can be applied at method level (overrides class-level annotation)</li>
 *     <li>Defaults to "unassigned" if not present</li>
 * </ul>
 * <p>
 * <b>Usage:</b>
 * <pre>
 *
 * // Option 1: Auto-registration (recommended)
 * // Add to src/test/resources/junit-platform.properties:
 * junit.jupiter.extensions.autodetection.enabled=true
 *
 * // Add to src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension:
 * com.fico.platform.testNexus.telemetry.OpenTelemetryTestExtension
 *
 * // Option 2: Manual registration in test base class
 * {@literal @}RegisterExtension
 * static OpenTelemetryTestExtension otelExtension = new OpenTelemetryTestExtension();
 *
 * // Option 3: Use @OpenTelemetryTest annotation
 * {@literal @}OpenTelemetryTest
 * class MyTestClass {
 *     {@literal @}Test
 *     void myTest() { ... }
 * }
 *
 * // Example with tags:
 * {@literal @}Tag("rest")
 * {@literal @}Tag("smoke")
 * {@literal @}TestBucket("payment_processing")
 * class PaymentRestTest {
 *     {@literal @}Test
 *     void testCheckout() {
 *         // Metrics will have test_type=rest, test_group=smoke, test_bucket=payment_processing
 *     }
 *
 *     {@literal @}Test
 *     {@literal @}TestBucket("refund_processing")
 *     void testRefund() {
 *         // Metrics will have test_type=rest, test_group=smoke, test_bucket=refund_processing (method overrides class)
 *     }
 * }
 * </pre>
 *
 * @since 1.8-SNAPSHOT
 * @see OpenTelemetryManager
 * @see TestMetricsCollector
 */
@Slf4j
public class OpenTelemetryTestExtension implements
        BeforeAllCallback,
        AfterAllCallback,
        BeforeEachCallback,
        AfterEachCallback,
        TestWatcher {

    private static final Logger LOGGER =
            Logger.getLogger(OpenTelemetryTestExtension.class.getName());

    private static final TestMetricsCollector metricsCollector =
            new TestMetricsCollector();

    // Store spans for each test method (thread-safe for parallel test execution)
    private final Map<String, Span> testSpans = new ConcurrentHashMap<>();
    private final Map<String, Long> testStartTimes = new ConcurrentHashMap<>();

    /**
     * Default constructor for JUnit 5 extension.
     * JUnit automatically instantiates extensions, so this constructor is required.
     */
    public OpenTelemetryTestExtension() {
        // Default constructor for JUnit extension
    }

    /**
     * Called before all tests in a test class.
     * Logs the test suite start.
     *
     * @param context the extension context
     */
    @Override
    public void beforeAll(ExtensionContext context) {
        String suiteName = context.getRequiredTestClass().getSimpleName();
        LOGGER.info("Starting test suite: " + suiteName);
    }

    /**
     * Called before each test method.
     * Creates and starts a span for the test execution.
     *
     * @param context the extension context
     */
    @Override
    public void beforeEach(ExtensionContext context) {
        if (!OpenTelemetryManager.getInstance().isTracesEnabled()) {
            return;
        }

        String testName = getTestName(context);
        String className = context.getRequiredTestClass().getSimpleName();
        String methodName = context.getRequiredTestMethod().getName();
        String testType = getTestType(context);
        String testGroup = getTestGroup(context);
        String testBucket = getTestBucket(context);

        // Get service-level attributes
        String serviceName = System.getProperty("otel.service.name", "testNexus-tests");
        String environment = System.getProperty("test.environment", "local");
        String testRunId = System.getProperty(
                "test.run.id",
                System.currentTimeMillis() + "-" + Long.toHexString(System.nanoTime()));

        // Create a span for this test with all metadata
        Tracer tracer = OpenTelemetryManager.getInstance().getTracer();

        Span span = tracer.spanBuilder(testName)
                .setAttribute("test.type", "junit5")
                .setAttribute("test.name", testName)
                .setAttribute("test.class", className)
                .setAttribute("test.method", methodName)
                .setAttribute("test.type_category", testType)
                .setAttribute("test.group", testGroup)
                .setAttribute("test.bucket", testBucket)
                .setAttribute("service.name", serviceName)
                .setAttribute("environment", environment)
                .setAttribute("test.run_id", testRunId)
                .startSpan();

        testSpans.put(testName, span);
        testStartTimes.put(testName, System.currentTimeMillis());

        LOGGER.fine("Started span for test: " + testName);
    }

    /**
     * Called after each test method.
     * Ends the span for the test (if not already ended by TestWatcher).
     *
     * @param context the extension context
     */
    @Override
    public void afterEach(ExtensionContext context) {
        String testName = getTestName(context);

        // Clean up span if it wasn't already ended
        Span span = testSpans.remove(testName);
        if (span != null) {
            span.end();
            LOGGER.fine("Ended span for test: " + testName);
        }

        testStartTimes.remove(testName);
    }

    /**
     * Called after all tests in a test class.
     * Logs the test suite completion and current metrics summary.
     *
     * @param context the extension context
     */
    @Override
    public void afterAll(ExtensionContext context) {
        String suiteName = context.getRequiredTestClass().getSimpleName();
        TestMetricsCollector.MetricsSummary summary = metricsCollector.getSummary();

        LOGGER.info(String.format(
                "Test suite completed: %s - %s",
                suiteName,
                summary
        ));

        // Push metrics to Pushgateway for persistent storage
        // This ensures metrics survive after JVM shutdown and enables historical analysis
        boolean pushed = metricsCollector.pushToPushgateway();
        if (pushed) {
            LOGGER.info("Metrics pushed to Pushgateway for persistent storage");
        }
    }

    /**
     * Called when a test successfully completes.
     *
     * @param context the extension context
     */
    @Override
    public void testSuccessful(ExtensionContext context) {
        String testName = getTestName(context);
        String testType = getTestType(context);
        String testGroup = getTestGroup(context);
        String testBucket = getTestBucket(context);
        Long durationMs = calculateDuration(testName);

        // Record metrics with test metadata and duration
        metricsCollector.recordPass(
                testName,
                testType,
                testGroup,
                testBucket,
                durationMs
        );

        // Update span status
        Span span = testSpans.get(testName);
        if (span != null) {
            span.setStatus(StatusCode.OK);
            span.setAttribute("test.result", "passed");
            span.setAttribute("test.type_category", testType);
            span.setAttribute("test.group", testGroup);
            span.setAttribute("test.bucket", testBucket);
            addTestDuration(span, testName);
            span.end();
            testSpans.remove(testName);
        }

        // NOTE:
        // The supplied screenshot ends here and does not show approximately
        // lines 246-248 before the next screenshot begins at line 249.
    }

    /**
     * Called when a test fails.
     *
     * @param context the extension context
     * @param cause   the throwable that caused the failure
     */
    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        String testName = getTestName(context);
        String testType = getTestType(context);
        String testGroup = getTestGroup(context);
        String testBucket = getTestBucket(context);
        Long durationMs = calculateDuration(testName);

        // Record metrics with test metadata and duration
        metricsCollector.recordFailure(
                testName,
                cause,
                testType,
                testGroup,
                testBucket,
                durationMs
        );

        // Update span status
        Span span = testSpans.get(testName);
        if (span != null) {
            span.setStatus(StatusCode.ERROR, cause.getMessage());
            span.setAttribute("test.result", "failed");
            span.setAttribute("test.type_category", testType);
            span.setAttribute("test.group", testGroup);
            span.setAttribute("test.bucket", testBucket);
            span.setAttribute("error.type", cause.getClass().getName());
            span.setAttribute(
                    "error.message",
                    cause.getMessage() != null ? cause.getMessage() : ""
            );

            // Record exception details in span
            span.recordException(cause);

            addTestDuration(span, testName);
            span.end();
            testSpans.remove(testName);
        }

        LOGGER.severe("✖ Test failed: " + testName + " - " + cause.getMessage());
    }

    /**
     * Called when a test is aborted.
     *
     * @param context the extension context
     * @param cause   the throwable that caused the abort
     */
    @Override
    public void testAborted(ExtensionContext context, Throwable cause) {
        String testName = getTestName(context);
        String testType = getTestType(context);
        String testGroup = getTestGroup(context);
        String testBucket = getTestBucket(context);
        Long durationMs = calculateDuration(testName);

        // Record metrics with test metadata and duration
        metricsCollector.recordFailure(
                testName,
                cause,
                testType,
                testGroup,
                testBucket,
                durationMs
        );

        // Update span status
        Span span = testSpans.get(testName);
        if (span != null) {
            span.setStatus(StatusCode.ERROR, "Test aborted: " + cause.getMessage());
            span.setAttribute("test.result", "aborted");
            span.setAttribute("test.type_category", testType);
            span.setAttribute("test.group", testGroup);
            span.setAttribute("test.bucket", testBucket);
            span.setAttribute("error.type", cause.getClass().getName());
            span.setAttribute(
                    "error.message",
                    cause.getMessage() != null ? cause.getMessage() : ""
            );

            // Record exception details in span
            span.recordException(cause);

            addTestDuration(span, testName);
            span.end();
            testSpans.remove(testName);
        }

        LOGGER.warning("⚠ Test aborted: " + testName + " - " + cause.getMessage());
    }

    /**
     * Called when a test is disabled.
     *
     * @param context the extension context
     * @param reason  optional reason for disabling
     */
    @Override
    public void testDisabled(ExtensionContext context, Optional<String> reason) {
        String testName = getTestName(context);
        String testType = getTestType(context);
        String testGroup = getTestGroup(context);
        String testBucket = getTestBucket(context);

        // Record metrics with test metadata
        metricsCollector.recordSkipped(testName, testType, testGroup, testBucket);

        // Create a short-lived span for disabled test
        if (OpenTelemetryManager.getInstance().isTracesEnabled()) {
            String serviceName =
                    System.getProperty("otel.service.name", "testNexus-tests");

            String environment =
                    System.getProperty("test.environment", "local");

            String testRunId = System.getProperty(
                    "test.run.id",
                    System.currentTimeMillis() + "-" + Long.toHexString(System.nanoTime()));

            Tracer tracer = OpenTelemetryManager.getInstance().getTracer();

            Span span = tracer.spanBuilder(testName)
                    .setAttribute("test.type", "junit5")
                    .setAttribute("test.name", testName)
                    .setAttribute(
                            "test.class",
                            context.getRequiredTestClass().getSimpleName()
                    )
                    .setAttribute(
                            "test.method",
                            context.getRequiredTestMethod().getName()
                    )
                    .setAttribute("test.type_category", testType)
                    .setAttribute("test.group", testGroup)
                    .setAttribute("test.bucket", testBucket)
                    .setAttribute("service.name", serviceName)
                    .setAttribute("environment", environment)
                    .setAttribute("test.run_id", testRunId)
                    .setAttribute("test.result", "disabled")
                    .setAttribute(
                            "test.skip.reason",
                            reason.orElse("No reason provided")
                    )
                    .startSpan();

            span.end();
        }

        LOGGER.info(
                "⊘ Test disabled: " + testName + " - " +
                        reason.orElse("No reason provided")
        );
    }

    /**
     * Constructs a fully qualified test name from the context.
     *
     * @param context the extension context
     * @return the test name in format "ClassName.methodName"
     */
    private String getTestName(ExtensionContext context) {
        String className = context.getRequiredTestClass().getSimpleName();
        String methodName = context.getRequiredTestMethod().getName();
        return className + "." + methodName;
    }

    /**
     * Extracts test type from JUnit tags.
     * Looks for tags like @Tag("rest") or @Tag("grpc").
     *
     * @param context the extension context
     * @return the test type (rest/grpc/unknown)
     */
    private String getTestType(ExtensionContext context) {
        // Check method-level tags first, then class-level tags
        if (context.getTags().contains("rest")) {
            return "rest";
        } else if (context.getTags().contains("grpc")) {
            return "grpc";
        }

        return "unknown";
    }

    /**
     * Extracsts test group from junit tags.
     * Looks for tags like @Tag("smoke") or @Tag("regression)
     *
     * @param context the extension context
     * @return the test group (smoke/regresion/unknown)
     */
    private String getTestGroup(ExtensionContext context) {
        if(context.getTags().contains("smoke")) {
            return "smoke";
        } else if(context.getTags().contains("regression")) {
            return "regression";
        } else if(context.getTags().contains("integration")) {
            return "integration";
        } else if(context.getTags().contains("unit")) {
            return "unit";
        }
        return "unknown";
     }

    /**
     * Extracts test bucket from @TestBucket annotation
     * Method-level annotation takes precedence over class-level annotation.
     *
     * @param context the extension context
     * @return the test bucket value, or "unassigned" if not present
     */
    private String getTestBucket(ExtensionContext context) {
        //Check method-level annotation first
        TestBucket methodAnnotation = context.getRequiredTestMethod().getAnnotation(TestBucket.class);
        if(methodAnnotation != null) {
            return methodAnnotation.value();
        }
        TestBucket classAnnotation = context.getRequiredTestClass().getAnnotation(TestBucket.class);
        if(classAnnotation != null) {
            return classAnnotation.value();
        }
        return "unassigned";
    }

    /**
     * Calculate test duration in milliseconds.
     * @param testName the test name
     * @return duration in milliseconds, or 0 if start time is not found.
     */
    private long calculateDuration(String testName) {
        Long startTime = testStartTimes.get(testName);
        if(startTime != null) {
            return System.currentTimeMillis() - startTime;
        }
        return 0;
    }

    /**
     * Adds test duration attribute to span if start time is available
     * @param span
     * @param testName
     */
    private void addTestDuration(Span span, String testName) {
        Long startTime = testStartTimes.get(testName);
        if(startTime != null) {
            long durationMs = System.currentTimeMillis() - startTime;
            span.setAttribute("test.duration_ms", durationMs);
        }
    }

    public static TestMetricsCollector getMetricsCollector() {
        return metricsCollector;
    }
}
