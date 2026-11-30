package org.sun.testnexus.playwright;

import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Function;

record PlaywrightConfig(Engine browser, boolean headless, int launchTimeoutMs,
                        int actionTimeoutMs, int navigationTimeoutMs, String baseUrl,
                        Path executablePath) {
    private static final String PREFIX = "testNexus.ui.";

    enum Engine {
        CHROMIUM, FIREFOX, WEBKIT
    }

    static PlaywrightConfig load() {
        return load(System::getProperty, System::getenv);
    }

    static PlaywrightConfig load(Function<String, String> properties, Function<String, String> environment) {
        Function<String, String> settings = name -> {
            String key = PREFIX + name;
            String value = properties.apply(key);
            if (value == null) {
                value = environment.apply(key.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_'));
            }
            return value == null ? null : value.trim();
        };

        String browser = setting(settings, "browser", "chromium");
        Engine engine;
        try {
            engine = Engine.valueOf(browser.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException(PREFIX + "browser must be chromium, firefox, or webkit", failure);
        }

        String headless = setting(settings, "headless", "true");
        if (!headless.equalsIgnoreCase("true") && !headless.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException(PREFIX + "headless must be true or false");
        }

        String baseUrl = settings.apply("base-url");
        if (baseUrl != null) {
            URI uri = URI.create(baseUrl);
            if (uri.getHost() == null
                    || (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException(PREFIX + "base-url must be an absolute HTTP(S) URL");
            }
        }

        String executable = settings.apply("executable-path");
        if (executable != null && executable.isBlank()) {
            throw new IllegalArgumentException(PREFIX + "executable-path must be a non-empty path");
        }
        return new PlaywrightConfig(engine, Boolean.parseBoolean(headless),
                timeout(settings, "launch-timeout-ms"), timeout(settings, "action-timeout-ms"),
                timeout(settings, "navigation-timeout-ms"), baseUrl,
                executable == null ? null : Path.of(executable));
    }

    private static String setting(Function<String, String> settings, String name, String fallback) {
        String value = settings.apply(name);
        return value == null ? fallback : value;
    }

    private static int timeout(Function<String, String> settings, String name) {
        try {
            int value = Integer.parseInt(setting(settings, name, "30000"));
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException(PREFIX + name + " must be a positive integer", failure);
        }
        throw new IllegalArgumentException(PREFIX + name + " must be a positive integer");
    }
}
