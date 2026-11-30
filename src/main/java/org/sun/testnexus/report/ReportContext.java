package org.sun.testnexus.report;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/** Immutable test ownership plus concurrency-safe call counters. */
public final class ReportContext {
    public enum OwnerType {
        TEST,
        FIXTURE
    }

    private final String junitUniqueId;
    private final String allureUuid;
    private final ReportProtocol protocol;
    private final OwnerType ownerType;
    private final ReportState state;
    private final AtomicInteger callSequence = new AtomicInteger();

    ReportContext(String junitUniqueId, String allureUuid, ReportProtocol protocol,
                  OwnerType ownerType, ReportState state) {
        this.junitUniqueId = Objects.requireNonNull(junitUniqueId, "junitUniqueId");
        this.allureUuid = Objects.requireNonNull(allureUuid, "allureUuid");
        this.protocol = Objects.requireNonNull(protocol, "protocol");
        this.ownerType = Objects.requireNonNull(ownerType, "ownerType");
        this.state = Objects.requireNonNull(state, "state");
    }

    public String junitUniqueId() {
        return junitUniqueId;
    }

    public String allureUuid() {
        return allureUuid;
    }

    public ReportProtocol protocol() {
        return protocol;
    }

    public OwnerType ownerType() {
        return ownerType;
    }

    public int nextCallSequence() {
        return callSequence.incrementAndGet();
    }

    ReportState state() {
        return state;
    }
}
