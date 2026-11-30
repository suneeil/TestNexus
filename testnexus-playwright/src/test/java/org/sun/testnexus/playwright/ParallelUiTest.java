package org.sun.testnexus.playwright;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

class ParallelUiTest {
    private static final String FIXTURE_PREFIX = "Parallel fixture ";

    @Test
    void isolatesConcurrentInvocations(@TempDir Path evidence) throws IOException {
        Path results = Path.of(System.getProperty("allure.results.directory"));
        for (int workers : List.of(2, 4)) {
            // Each launcher request has exactly one wave of barrier participants.
            for (int wave = 1; wave <= 2; wave++) {
                Path waveEvidence = Files.createDirectory(evidence.resolve("workers-" + workers + "-wave-" + wave));
                verifyWave(workers, wave, waveEvidence, results);
            }
        }
    }

    private static void verifyWave(int workers, int wave, Path evidence, Path results) throws IOException {
        Set<Path> previous = new HashSet<>(resultFiles(results));
        var listener = new SummaryGeneratingListener();
        var request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectClass(workers == 2 ? TwoWorkerFixture.class : FourWorkerFixture.class))
                .configurationParameter("junit.jupiter.execution.parallel.enabled", "true")
                .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
                .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism",
                        Integer.toString(workers))
                .configurationParameter("junit.jupiter.execution.parallel.config.fixed.max-pool-size",
                        Integer.toString(workers))
                .configurationParameter("testNexus.ui.evidence-directory", evidence.toString())
                .configurationParameter("testNexus.ui.screenshot", "failure")
                .configurationParameter("testNexus.ui.browser-logs", "failure")
                .configurationParameter("testNexus.ui.video", "failure")
                .configurationParameter("testNexus.ui.trace", "failure")
                .build();

        LauncherFactory.create().execute(request, listener);

        var summary = listener.getSummary();
        String waveLabel = workers + " workers, wave " + wave;
        var unexpected = summary.getFailures().stream()
                .map(failure -> failure.getException())
                .filter(failure -> !(failure instanceof org.opentest4j.AssertionFailedError)
                        || failure.getMessage() == null || !failure.getMessage().startsWith(FIXTURE_PREFIX))
                .toList();
        if (!unexpected.isEmpty()) {
            var failure = new AssertionError("Unexpected fixture exceptions for " + waveLabel);
            unexpected.forEach(failure::addSuppressed);
            throw failure;
        }
        assertEquals(workers, summary.getTestsFailedCount(), waveLabel);
        Set<String> markers = new HashSet<>();
        for (var failure : summary.getFailures()) {
            String message = failure.getException().getMessage();
            markers.add(message);
        }
        assertEquals(workers, markers.size());

        Map<String, Path> evidenceByLog = new HashMap<>();
        try (var directories = Files.list(evidence)) {
            for (Path directory : directories.filter(Files::isDirectory).toList()) {
                assertNull(evidenceByLog.put(Files.readString(directory.resolve("browser-errors.txt")), directory));
            }
        }
        assertEquals(workers, evidenceByLog.size());
        Set<String> referenced = new HashSet<>();
        for (Path file : resultFiles(results)) {
            if (!previous.contains(file)) {
                JsonObject report = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                String marker = report.getAsJsonObject("statusDetails").get("message").getAsString();
                assertTrue(markers.remove(marker), "Unexpected or repeated fixture result");
                Path ownedEvidence = evidenceByLog.remove("Console error: " + marker);
                assertTrue(ownedEvidence != null, "Missing local evidence for " + marker);
                assertAttachments(report, results, ownedEvidence, referenced);
            }
        }
        assertTrue(markers.isEmpty(), "Some fixture results have no Allure report");
        assertEquals(4 * workers, referenced.size());
        assertTrue(evidenceByLog.isEmpty());
    }

    private static List<Path> resultFiles(Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return List.of();
        }
        try (var files = Files.list(directory)) {
            return files.filter(file -> file.getFileName().toString().endsWith("-result.json")).toList();
        }
    }

    private static void assertAttachments(JsonObject report, Path results, Path evidence, Set<String> referenced)
            throws IOException {
        assertEquals("failed", report.get("status").getAsString());
        Map<String, Path> attachments = new HashMap<>();
        for (var entry : report.getAsJsonArray("attachments")) {
            var attachment = entry.getAsJsonObject();
            String source = attachment.get("source").getAsString();
            assertTrue(referenced.add(source), "The same attachment belongs to multiple reports");
            Path file = results.resolve(source);
            assertTrue(Files.size(file) > 0);
            String type = attachment.get("type").getAsString();
            String name = attachment.get("name").getAsString();
            Path local = "video/webm".equals(type) ? evidence.resolve("video").resolve(name) : evidence.resolve(name);
            assertEquals(-1L, Files.mismatch(local, file), "Allure attached another invocation's " + type);
            assertNull(attachments.put(type, file));
        }
        assertEquals(Set.of("image/png", "video/webm", "application/zip", "text/plain"), attachments.keySet());
    }

    abstract static class Fixture {
        private final int workers;
        private final CyclicBarrier barrier;
        private final AtomicInteger active;
        private Thread owner;
        private Page fixturePage;

        Fixture(int workers, CyclicBarrier barrier, AtomicInteger active) {
            this.workers = workers;
            this.barrier = barrier;
            this.active = active;
        }

        @BeforeEach
        void trackOwner(Page page) {
            owner = Thread.currentThread();
            fixturePage = page;
        }

        @AfterEach
        void checkOwner(Page page) {
            assertSame(owner, Thread.currentThread());
            assertSame(fixturePage, page);
        }

        void exercise(Page page, int participant) throws Exception {
            assertSame(owner, Thread.currentThread());
            assertSame(fixturePage, page);
            String marker = FIXTURE_PREFIX + workers + "/" + participant;
            page.route("https://phase4.invalid/", route -> route.fulfill(
                    new Route.FulfillOptions().setContentType("text/html").setBody("<h1>Parallel test</h1>")));
            page.navigate("https://phase4.invalid/");
            assertEquals("", page.evaluate("document.cookie"));
            assertNull(page.evaluate("localStorage.getItem('owner')"));
            page.evaluate("""
                    marker => {
                        document.cookie = 'owner=' + marker;
                        localStorage.setItem('owner', marker);
                        document.querySelector('h1').textContent = marker;
                        console.error(marker);
                    }
                    """, marker);

            int concurrent = active.incrementAndGet();
            try {
                assertTrue(concurrent <= workers, "Exceeded the fixed worker count");
                barrier.await(30, TimeUnit.SECONDS);
                assertEquals(workers, active.get(), "Invocations did not overlap");
                assertEquals("owner=" + marker, page.evaluate("document.cookie"));
                assertEquals(marker, page.evaluate("localStorage.getItem('owner')"));
                barrier.await(30, TimeUnit.SECONDS);
            } finally {
                active.decrementAndGet();
            }
            fail(marker);
        }
    }

    static class TwoWorkerFixture extends Fixture {
        private static final CyclicBarrier BARRIER = new CyclicBarrier(2);
        private static final AtomicInteger ACTIVE = new AtomicInteger();

        TwoWorkerFixture() {
            super(2, BARRIER, ACTIVE);
        }

        @UiTest
        void first(Page page) throws Exception {
            exercise(page, 1);
        }

        @UiTest
        void second(Page page) throws Exception {
            exercise(page, 2);
        }
    }

    static class FourWorkerFixture extends Fixture {
        private static final CyclicBarrier BARRIER = new CyclicBarrier(4);
        private static final AtomicInteger ACTIVE = new AtomicInteger();

        FourWorkerFixture() {
            super(4, BARRIER, ACTIVE);
        }

        @UiTest
        void first(Page page) throws Exception {
            exercise(page, 1);
        }

        @UiTest
        void second(Page page) throws Exception {
            exercise(page, 2);
        }

        @UiTest
        void third(Page page) throws Exception {
            exercise(page, 3);
        }

        @UiTest
        void fourth(Page page) throws Exception {
            exercise(page, 4);
        }
    }
}
