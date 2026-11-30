package org.sun.testnexus.playwright;

import com.microsoft.playwright.PlaywrightException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaywrightSessionTest {
    @Test
    void closesPageAndBrowser() {
        try (var session = PlaywrightSession.open(PlaywrightConfig.load())) {
            var page = session.page();
            var browser = page.context().browser();
            session.close();

            assertTrue(page.isClosed());
            assertTrue(!browser.isConnected());
        }
    }

    @Test
    void propagatesLaunchFailureAndCanOpenAnotherSession(@TempDir Path tempDirectory) {
        var config = PlaywrightConfig.load();
        var invalid = new PlaywrightConfig(config.browser(), config.headless(), config.launchTimeoutMs(),
                config.actionTimeoutMs(), config.navigationTimeoutMs(), config.baseUrl(),
                tempDirectory.resolve("missing-browser"));

        assertThrows(PlaywrightException.class, () -> PlaywrightSession.open(invalid));
        try (var session = PlaywrightSession.open(config)) {
            assertTrue(!session.page().isClosed());
        }
    }
}
