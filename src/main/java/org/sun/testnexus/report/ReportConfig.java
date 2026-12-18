package org.sun.testnexus.report;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Runtime configuration shared by REST and gRPC reporting. */
public final class ReportConfig {
    public static final int DEFAULT_MAX_BODY_BYTES = 1_048_576;

    private static final String MAX_BODY_BYTES = "testNexus.report.max-body-bytes";
    private static final String MASKED_HEADERS = "testNexus.report.masked-headers";
    private static final String INCLUDE_PAYLOADS = "testNexus.report.include-payloads";
    private static final Set<String> DEFAULT_MASKED_HEADERS = Set.of(
            "Authorization",
            "Proxy-Authorization",
            "Cookie",
            "Set-Cookie",
            "X-API-Key",
            "X-User-Id",
            "Api-Key"
    );

    private ReportConfig() {
    }

    static boolean includePayloads() {
        String configured = property(INCLUDE_PAYLOADS);
        return configured == null || Boolean.parseBoolean(configured.trim());
    }

    public static int maxBodyBytes() {
        String configured = property(MAX_BODY_BYTES);
        if(configured == null || configured.isBlank()) {
            return DEFAULT_MAX_BODY_BYTES;
        }
        try {
            int value = Integer.parseInt(configured);
            if(value <= 0) {
                throw new IllegalArgumentException(MAX_BODY_BYTES + " must be greater than zero");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(MAX_BODY_BYTES + " must be a positive integer", e);
        }
    }

    public static Set<String> maskedHeaders() {
        TreeSet<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        result.addAll(DEFAULT_MASKED_HEADERS);
        String configured = property(MASKED_HEADERS);
        if(configured != null && !configured.isBlank()) {
            result.addAll(Arrays.stream(configured.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .collect(Collectors.toSet()));
        }
        return Collections.unmodifiableSet(result);
    }

    private static String property(String name) {
        String value = System.getProperty(name);
        if(value != null) {
            return value;
        }
        return System.getenv(name.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_'));
    }
}
