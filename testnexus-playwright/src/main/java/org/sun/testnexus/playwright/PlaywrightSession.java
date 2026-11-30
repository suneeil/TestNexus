package org.sun.testnexus.playwright;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

import java.io.IOException;
import java.io.UncheckedIOException;

final class PlaywrightSession implements AutoCloseable {
    private final Thread owner = Thread.currentThread();
    private Playwright playwright;
    private Browser browser;
    private BrowserContext context;
    private Page page;
    private boolean closed;

    private PlaywrightSession() {
    }

    static PlaywrightSession open(PlaywrightConfig config) {
        return open(config, null);
    }

    static PlaywrightSession open(PlaywrightConfig config, TestEvidenceManager evidence) {
        PlaywrightSession session = new PlaywrightSession();
        try {
            session.playwright = Playwright.create();
            BrowserType browserType = switch (config.browser()) {
                case CHROMIUM -> session.playwright.chromium();
                case FIREFOX -> session.playwright.firefox();
                case WEBKIT -> session.playwright.webkit();
            };
            BrowserType.LaunchOptions launchOptions = new BrowserType.LaunchOptions()
                    .setHeadless(config.headless())
                    .setTimeout(config.launchTimeoutMs());
            if (config.executablePath() != null) {
                launchOptions.setExecutablePath(config.executablePath());
            }
            session.browser = browserType.launch(launchOptions);

            Browser.NewContextOptions contextOptions = new Browser.NewContextOptions();
            if (config.baseUrl() != null) {
                contextOptions.setBaseURL(config.baseUrl());
            }
            if (evidence != null) {
                try {
                    evidence.configure(contextOptions);
                } catch (IOException failure) {
                    throw new UncheckedIOException("Unable to configure video recording", failure);
                }
            }
            session.context = session.browser.newContext(contextOptions);
            if (evidence != null) {
                evidence.start(session.context);
            }
            session.context.setDefaultTimeout(config.actionTimeoutMs());
            session.context.setDefaultNavigationTimeout(config.navigationTimeoutMs());
            session.page = session.context.newPage();
            return session;
        } catch (RuntimeException | Error failure) {
            try {
                session.close();
            } catch (RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    Page page() {
        checkOwner();
        return page;
    }

    void captureEvidence(TestEvidenceManager evidence, Throwable failure) {
        checkOwner();
        evidence.capture(context, failure);
    }

    @Override
    public void close() {
        checkOwner();
        if (closed) {
            return;
        }
        closed = true;
        try (Playwright driver = playwright; Browser launchedBrowser = browser; BrowserContext testContext = context) {
            // Closing the context also closes all pages, including popups.
        }
    }

    private void checkOwner() {
        if (Thread.currentThread() != owner) {
            throw new IllegalStateException("The Playwright session must be used on its owning test thread");
        }
    }
}
