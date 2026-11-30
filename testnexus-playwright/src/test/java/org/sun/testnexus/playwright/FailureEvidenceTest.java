package org.sun.testnexus.playwright;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

class FailureEvidenceTest {
    private static final String SETUP = "Evidence fixture: setup failure";
    private static final String BODY = "Evidence fixture: test failure";
    private static final String TEARDOWN = "Evidence fixture: teardown failure";
    private static final String PASSED = "Evidence fixture: passed";
    private static final String ABORTED = "Evidence fixture: aborted";

    @Test
    void keepsAndAttachesEvidenceOnlyForFailures(@TempDir Path evidence) throws IOException {
        Path results = Path.of(System.getProperty("allure.results.directory"));
        Set<Path> previousResults = new HashSet<>(resultFiles(results));
        var listener = new SummaryGeneratingListener();
        var request = LauncherDiscoveryRequestBuilder.request()
                .configurationParameter("junit.jupiter.execution.parallel.enabled", "false")
                .selectors(selectClass(EvidenceFixture.class))
                .configurationParameter("testNexus.ui.evidence-directory", evidence.toString())
                .configurationParameter("testNexus.ui.screenshot", "failure")
                .configurationParameter("testNexus.ui.video", "failure")
                .configurationParameter("testNexus.ui.trace", "failure")
                .configurationParameter("testNexus.ui.browser-logs", "failure")
                .build();

        LauncherFactory.create().execute(request, listener);

        var summary = listener.getSummary();
        assertEquals(3, summary.getTestsFailedCount());
        assertEquals(1, summary.getTestsSucceededCount());
        assertEquals(1, summary.getTestsAbortedCount());

        Map<String, JsonObject> reports = new HashMap<>();
        for (Path file : resultFiles(results)) {
            if (!previousResults.contains(file)) {
                var report = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                reports.put(report.get("name").getAsString(), report);
            }
        }
        assertEquals(Set.of(SETUP, BODY, TEARDOWN, PASSED, ABORTED), reports.keySet());
        var attachmentSources = new HashSet<String>();
        for (String name : List.of(SETUP, BODY, TEARDOWN)) {
            JsonObject report = reports.get(name);
            assertEquals("failed", report.get("status").getAsString());
            assertTrue(report.getAsJsonObject("statusDetails").get("message").getAsString().contains(name));
            assertArtifacts(report, results, name, attachmentSources);
        }
        assertEquals("passed", reports.get(PASSED).get("status").getAsString());
        assertEquals("skipped", reports.get(ABORTED).get("status").getAsString());
        for (String name : List.of(PASSED, ABORTED)) {
            JsonObject report = reports.get(name);
            assertTrue(!report.has("attachments") || report.getAsJsonArray("attachments").isEmpty());
        }
        try (var invocations = Files.list(evidence)) {
            assertEquals(3, invocations.filter(Files::isDirectory).count());
        }
    }

    private static List<Path> resultFiles(Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return List.of();
        }
        try (var entries = Files.list(directory)) {
            return entries.filter(path -> path.getFileName().toString().endsWith("-result.json")).toList();
        }
    }

    private static void assertArtifacts(JsonObject report, Path results, String name,
                                        Set<String> attachmentSources) throws IOException {
        Map<String, Path> artifacts = new HashMap<>();
        for (var element : report.getAsJsonArray("attachments")) {
            var attachment = element.getAsJsonObject();
            String source = attachment.get("source").getAsString();
            assertTrue(attachmentSources.add(source), "An attachment is shared across test results");
            artifacts.put(attachment.get("type").getAsString(), results.resolve(source));
        }
        assertEquals(Set.of("image/png", "video/webm", "application/zip", "text/plain"), artifacts.keySet());
        assertNotNull(ImageIO.read(artifacts.get("image/png").toFile()));
        try (var video = Files.newInputStream(artifacts.get("video/webm"))) {
            assertArrayEquals(new byte[]{0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}, video.readNBytes(4));
        }
        try (var zip = new ZipFile(artifacts.get("application/zip").toFile())) {
            assertTrue(zip.stream().anyMatch(entry -> entry.getName().endsWith(".trace")));
        }
        String logs = Files.readString(artifacts.get("text/plain"));
        assertTrue(logs.contains("Console error: " + name));
        assertTrue(logs.contains("JavaScript exception: ") && logs.contains("Unhandled " + name));
    }

    static class EvidenceFixture {
        @BeforeEach
        void createErrors(Page page, TestInfo test) {
            String name = test.getDisplayName();
            page.setContent("<script>console.error('" + name + "'); throw new Error('Unhandled "
                    + name + "');</script><h1>Evidence fixture</h1>");
            if (SETUP.equals(name)) {
                fail(SETUP);
            }
        }

        @UiTest
        @DisplayName(SETUP)
        void setupFailure() {
            fail("The test body ran after setup failed");
        }

        @UiTest
        @DisplayName(BODY)
        void bodyFailure() {
            fail(BODY);
        }

        @UiTest
        @DisplayName(TEARDOWN)
        void teardownFailure() {
        }

        @UiTest
        @DisplayName(PASSED)
        void passed() {
        }

        @UiTest
        @DisplayName(ABORTED)
        void aborted() {
            assumeTrue(false, ABORTED);
        }

        @AfterEach
        void failTeardown(TestInfo test) {
            if (TEARDOWN.equals(test.getDisplayName())) {
                fail(TEARDOWN);
            }
        }
    }
}
