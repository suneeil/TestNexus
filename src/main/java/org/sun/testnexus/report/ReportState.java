package org.sun.testnexus.report;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.UUID;

/** Mutable state shared by all parallel invocations of one test class. */
final class ReportState {
    private final ConcurrentMap<String, String> hosts = new ConcurrentHashMap<>();
    private final String containerUuid = UUID.randomUUID().toString();
    private final AtomicBoolean containerStarted = new AtomicBoolean();

    Map<String, String> hosts() {
        return hosts;
    }

    String containerUuid() {
        return containerUuid;
    }

    boolean startContainerOnce() {
        return containerStarted.compareAndSet(false, true);
    }

    boolean containerStarted() {
        return containerStarted.get();
    }
}
