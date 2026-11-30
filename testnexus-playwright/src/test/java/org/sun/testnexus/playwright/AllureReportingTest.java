package org.sun.testnexus.playwright;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

class AllureReportingTest {
    private static final String INPUT_VALUE = "test-value-that-must-be-redacted";
    private static final String EXPECTED_FAILURE = "Intentional Allure verification failure";

    @Test
    void recordsNativeActionsAndTestOutcomes() throws IOException {
        Path results = Path.of(System.getProperty("allure.results.directory"));
        Set<Path> priorResults = new HashSet<>(resultFiles(results));
        var listener = new SummaryGeneratingListener();
        var request = LauncherDiscoveryRequestBuilder.request()
                .configurationParameter("junit.jupiter.execution.parallel.enabled", "false")
                .selectors(selectClass(ReportingFixture.class))
                .build();

        LauncherFactory.create().execute(request, listener);

        var summary = listener.getSummary();
        assertEquals(1, summary.getTestsSucceededCount());
        assertEquals(1, summary.getTestsFailedCount());
        assertEquals(EXPECTED_FAILURE, summary.getFailures().getFirst().getException().getMessage());

        List<JsonObject> fixtureResults = new ArrayList<>();
        for (Path file : resultFiles(results)) {
            if (!priorResults.contains(file)) {
                fixtureResults.add(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
            }
        }
        assertEquals(2, fixtureResults.size());
        assertResult(fixtureResults, "Allure fixture: passing UI scenario", "passed");
        assertResult(fixtureResults, "Allure fixture: intentional failure", "failed");
    }

    private static List<Path> resultFiles(Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return List.of();
        }
        try (var entries = Files.list(directory)) {
            return entries.filter(path -> path.getFileName().toString().endsWith("-result.json")).toList();
        }
    }

    private static void assertResult(List<JsonObject> results, String name, String status) {
        JsonObject result = results.stream()
                .filter(item -> item.get("name").getAsString().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("Missing Allure result for " + name));
        assertEquals(status, result.get("status").getAsString());
        assertTimed(result);
        assertFalse(result.toString().contains(INPUT_VALUE), "The result exposes the input value");

        var steps = result.getAsJsonArray("steps").asList().stream()
                .map(step -> step.getAsJsonObject()).toList();
        for (String action : List.of("navigat", "fill", "click")) {
            JsonObject step = steps.stream()
                    .filter(item -> item.get("name").getAsString().toLowerCase(Locale.ROOT).contains(action))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing " + action + " step for " + name));
            assertEquals("passed", step.get("status").getAsString());
            assertTimed(step);
        }
    }

    private static void assertTimed(JsonObject item) {
        long start = item.get("start").getAsLong();
        long stop = item.get("stop").getAsLong();
        assertTrue(start > 0 && stop >= start, "Expected valid Allure timing");
    }

    static class ReportingFixture {
        @UiTest
        @DisplayName("Allure fixture: passing UI scenario")
        void passingScenario(Page page) {
            exercisePage(page);
        }

        @UiTest
        @DisplayName("Allure fixture: intentional failure")
        void failingScenario(Page page) {
            exercisePage(page);
            fail(EXPECTED_FAILURE);
        }

        private static void exercisePage(Page page) {
            page.navigate("about:blank");
            page.setContent("<input aria-label='Name'><button>Save</button>");
            page.getByLabel("Name").fill(INPUT_VALUE);
            page.getByText("Save").click();
        }
    }
}
