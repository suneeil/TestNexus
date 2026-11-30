package org.sun.testnexus.report;

/** JUnit lifecycle bridge used by {@link RestReport}. */
public final class RestAllureExtension extends AbstractAllureReportExtension {
    public RestAllureExtension() {
        super(ReportProtocol.REST);
    }
}
