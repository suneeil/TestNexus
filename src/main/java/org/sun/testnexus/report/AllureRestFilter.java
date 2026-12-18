package org.sun.testnexus.report;

import io.restassured.filter.FilterContext;
import io.restassured.filter.OrderedFilter;
import io.restassured.http.Header;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.net.URI;
import java.util.Set;

/** REST Assured filter that writes bounded, masked request and response attachments. */
public final class AllureRestFilter implements OrderedFilter {
    private static final String MASK = "******";

    @Override
    public Response filter(FilterableRequestSpecification requestSpec,
                           FilterableResponseSpecification responseSpec,
                           FilterContext filterContext) {
        ReportContext context = ReportContextRegistry.current().orElse(null);
        int sequence = context == null ? 1 : context.nextCallSequence();
        String method = requestSpec.getMethod();
        String url = requestSpec.getURI();
        String endpoint = endpoint(url);

        AllureAttachmentWriter.attachText(context,
                attachmentName(sequence, method, "Request", endpoint, null),
                requestDetails(requestSpec, method, url));

        try {
            Response response = filterContext.next(requestSpec, responseSpec);
            AllureAttachmentWriter.attachText(context,
                    attachmentName(sequence, method, "Response", endpoint, response.getStatusCode()),
                    responseDetails(response));
            return response;
        } catch (RuntimeException | Error failure) {
            AllureAttachmentWriter.attachText(context,
                    attachmentName(sequence, method, "Response Error", endpoint, null),
                    failure.getClass().getName() + ": " + failure.getMessage());
            throw failure;
        }
    }

    @Override
    public int getOrder() {
        return Integer.MAX_VALUE;
    }

    private String requestDetails(FilterableRequestSpecification request, String method, String url) {
        StringBuilder result = new StringBuilder()
                .append("Method: ").append(method).append(System.lineSeparator())
                .append("URL: ").append(url).append(System.lineSeparator())
                .append(System.lineSeparator()).append("Headers:").append(System.lineSeparator())
                .append(headers(request.getHeaders()));

        if(!request.getCookies().asList().isEmpty()) {
            result.append(System.lineSeparator()).append("Cookies:").append(System.lineSeparator());
            request.getCookies().forEach(cookie -> result.append(cookie.getName()).append(": ").append(MASK)
                    .append(System.lineSeparator()));
        }
        if(!ReportConfig.includePayloads()) {
            return result.append(System.lineSeparator()).append("Request payload: <omitted>").toString();
        }
        if(request.getFormParams() != null && !request.getFormParams().isEmpty()) {
            result.append(System.lineSeparator()).append("Form Parameters:").append(System.lineSeparator());
            request.getFormParams().forEach((key, value) -> result.append(key).append(": ").append(value)
                    .append(System.lineSeparator()));
        }
        if(request.getBody() != null) {
            result.append(System.lineSeparator()).append("Request Body:").append(System.lineSeparator())
                    .append(BodyFormatter.format(request.getBody(), request.getContentType()));
        }
        return result.toString();
    }

    private String responseDetails(Response response) {
        StringBuilder result = new StringBuilder()
                .append("Status: ").append(response.getStatusLine()).append(System.lineSeparator())
                .append("Response Time: ").append(response.getTime()).append(" ms")
                .append(System.lineSeparator()).append(System.lineSeparator())
                .append("Headers:").append(System.lineSeparator())
                .append(headers(response.getHeaders()));

        byte[] body = ReportConfig.includePayloads() && response.getBody() != null
                ? response.asByteArray() : new byte[0];
        result.append(System.lineSeparator()).append("Response Body:").append(System.lineSeparator())
                .append(BodyFormatter.format(body, response.getContentType()));
        return result.toString();
    }

    private String headers(Iterable<Header> headers) {
        Set<String> masked = ReportConfig.maskedHeaders();
        StringBuilder result = new StringBuilder();
        for(Header header : headers) {
            result.append(header.getName()).append(": ")
                    .append(masked.contains(header.getName()) ? MASK : header.getValue())
                    .append(System.lineSeparator());
        }
        return result.length() == 0 ? "<none>" + System.lineSeparator() : result.toString();
    }

    private String attachmentName(int sequence, String method, String type, String endpoint, Integer status) {
        String statusPart = status == null ? "" : " - " + status;
        return "%02d - %s %s%s - %s".formatted(sequence, method, type, statusPart, endpoint);
    }

    private String endpoint(String url) {
        try {
            URI uri = URI.create(url);
            String path = uri.getRawPath();
            if(path == null || path.isBlank()) {
                path = "/";
            }
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException ignored) {
            return url;
        }
    }
}
