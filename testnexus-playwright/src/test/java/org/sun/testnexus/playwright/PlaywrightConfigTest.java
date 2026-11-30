package org.sun.testnexus.playwright;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaywrightConfigTest {
    @Test
    void usesHeadlessChromiumByDefault() {
        var config = PlaywrightConfig.load(key -> null, key -> null);

        assertEquals(PlaywrightConfig.Engine.CHROMIUM, config.browser());
        assertTrue(config.headless());
        assertEquals(30_000, config.navigationTimeoutMs());
    }

    @Test
    void prefersSystemPropertiesToEnvironmentSettings() {
        var properties = Map.of("testNexus.ui.browser", "webkit");
        var environment = Map.of("TESTNEXUS_UI_BROWSER", "firefox", "TESTNEXUS_UI_ACTION_TIMEOUT_MS", "2000");

        var config = PlaywrightConfig.load(properties::get, environment::get);

        assertEquals(PlaywrightConfig.Engine.WEBKIT, config.browser());
        assertEquals(2_000, config.actionTimeoutMs());
    }

    @Test
    void rejectsInvalidSettings() {
        var invalid = Map.of("headless", "yes", "browser", "safari", "base-url", "/relative",
                "launch-timeout-ms", "0", "action-timeout-ms", "abc");
        invalid.forEach((name, value) -> {
            var properties = Map.of("testNexus.ui." + name, value);
            assertThrows(IllegalArgumentException.class, () -> PlaywrightConfig.load(properties::get, key -> null));
        });
    }
}
