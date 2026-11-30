package org.sun.testnexus.report;

/** JUnit lifecycle bridge used by {@link GrpcReport}. */
public final class GrpcAllureExtension extends AbstractAllureReportExtension {
    public GrpcAllureExtension() {
        super(ReportProtocol.GRPC);
    }
}
