package org.sun.testnexus.playwright;

import com.microsoft.playwright.BrowserContext;

import java.util.ArrayList;
import java.util.List;

final class BrowserEventCollector {
    private static final int MAX_EVENTS = 100;
    private static final int MAX_EVENT_LENGTH = 2_000;
    private final List<String> entries = new ArrayList<>();
    private boolean truncated;

    void register(BrowserContext context) {
        context.onConsoleMessage(message -> {
            if ("error".equals(message.type())) {
                add("Console error", message.text());
            }
        });
        context.onWebError(error -> add("JavaScript exception", error.error()));
    }

    boolean isEmpty() {
        return entries.isEmpty();
    }

    String text() {
        return String.join("\n", entries) + (truncated ? "\nAdditional browser events omitted." : "");
    }

    private void add(String type, String detail) {
        if (entries.size() >= MAX_EVENTS) {
            truncated = true;
            return;
        }
        String value = detail.length() <= MAX_EVENT_LENGTH
                ? detail : detail.substring(0, MAX_EVENT_LENGTH) + "…";
        entries.add(type + ": " + value);
    }
}
