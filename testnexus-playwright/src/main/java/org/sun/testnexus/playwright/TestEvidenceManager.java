package org.sun.testnexus.playwright;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
import io.qameta.allure.Allure;
import io.qameta.allure.model.Attachment;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.opentest4j.TestAbortedException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class TestEvidenceManager implements AutoCloseable {
    private enum Retention {
        OFF, FAILURE, ALWAYS;

        boolean retains(Throwable failure) {
            return this == ALWAYS || (this == FAILURE && failure != null
                    && !(failure instanceof TestAbortedException));
        }
    }

    private final Retention screenshot;
    private final Retention video;
    private final Retention trace;
    private final Retention logs;
    private final Path root;
    private final BrowserEventCollector events = new BrowserEventCollector();
    private final List<Throwable> errors = new ArrayList<>();
    private Path directory;
    private String owner;
    private boolean keepVideo;
    private boolean captured;

    TestEvidenceManager(ExtensionContext context) {
        screenshot = retention(context, "screenshot", Retention.FAILURE);
        video = retention(context, "video", Retention.OFF);
        trace = retention(context, "trace", Retention.OFF);
        logs = retention(context, "browser-logs", Retention.FAILURE);
        root = Path.of(setting(context, "evidence-directory", "target/ui-evidence"));
    }

    void configure(Browser.NewContextOptions options) throws IOException {
        if (video != Retention.OFF) {
            options.setRecordVideoDir(Files.createDirectories(directory().resolve("video")));
        }
    }

    void start(BrowserContext context) {
        if (logs != Retention.OFF) {
            events.register(context);
        }
        if (trace != Retention.OFF) {
            context.tracing().start(new Tracing.StartOptions().setScreenshots(true).setSnapshots(true));
        }
    }

    void capture(BrowserContext context, Throwable failure) {
        owner = Allure.getLifecycle().getCurrentTestCase().orElse(null);
        keepVideo = video.retains(failure);
        if (screenshot.retains(failure)) {
            List<Page> pages = context.pages();
            for (int index = 0; index < pages.size(); index++) {
                Page page = pages.get(index);
                if (!page.isClosed()) {
                    String name = "screenshot-" + (index + 1) + ".png";
                    attempt(() -> page.screenshot(new Page.ScreenshotOptions()
                            .setPath(directory().resolve(name)).setTimeout(5_000)));
                }
            }
        }
        if (trace != Retention.OFF) {
            attempt(() -> {
                var options = new Tracing.StopOptions();
                if (trace.retains(failure)) {
                    options.setPath(directory().resolve("trace.zip"));
                }
                context.tracing().stop(options);
            });
        }
        if (logs.retains(failure) && !events.isEmpty()) {
            attempt(() -> Files.writeString(directory().resolve("browser-errors.txt"), events.text()));
        }
        captured = true;
    }

    @Override
    public void close() throws IOException {
        if (directory != null) {
            if (!captured) {
                attempt(() -> deleteTree(directory));
            } else {
                attempt(() -> finishFiles());
            }
        }
        if (!errors.isEmpty()) {
            var failure = new IOException("Unable to collect or finalize Playwright evidence");
            errors.forEach(failure::addSuppressed);
            throw failure;
        }
    }

    private void finishFiles() throws IOException {
        Path videos = directory.resolve("video");
        if (!keepVideo && Files.exists(videos)) {
            attempt(() -> deleteTree(videos));
        }
        List<Path> files;
        try (var paths = Files.walk(directory)) {
            files = paths.filter(Files::isRegularFile).sorted().toList();
        }
        for (Path file : files) {
            attempt(() -> attach(file));
        }
        if (files.isEmpty()) {
            attempt(() -> deleteTree(directory));
        }
    }

    private void attach(Path file) throws IOException {
        if (owner == null) {
            return;
        }
        String filename = file.getFileName().toString();
        String extension = filename.substring(filename.lastIndexOf('.'));
        String mediaType = switch (extension) {
            case ".png" -> "image/png";
            case ".zip" -> "application/zip";
            case ".webm" -> "video/webm";
            default -> "text/plain";
        };
        String source = UUID.randomUUID() + "-attachment" + extension;
        var lifecycle = Allure.getLifecycle();
        try (var input = Files.newInputStream(file)) {
            lifecycle.writeAttachment(source, input);
        }
        lifecycle.updateTestCase(owner, test -> test.getAttachments().add(new Attachment()
                .setName(filename).setType(mediaType).setSource(source)));
    }

    private Path directory() throws IOException {
        if (directory == null) {
            directory = Files.createTempDirectory(Files.createDirectories(root), "test-");
        }
        return directory;
    }

    private void attempt(EvidenceAction action) {
        try {
            action.run();
        } catch (IOException | RuntimeException failure) {
            errors.add(failure);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static Retention retention(ExtensionContext context, String name, Retention fallback) {
        String value = setting(context, name, fallback.name());
        try {
            return Retention.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("testNexus.ui." + name + " must be off, failure, or always", failure);
        }
    }

    private static String setting(ExtensionContext context, String name, String fallback) {
        String key = "testNexus.ui." + name;
        return context.getConfigurationParameter(key).orElseGet(() -> {
            String value = System.getenv(key.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_'));
            return value == null ? fallback : value;
        });
    }

    @FunctionalInterface
    private interface EvidenceAction {
        void run() throws IOException;
    }
}
