package org.sun.testnexus.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.protobuf.MessageOrBuilder;
import com.google.protobuf.util.JsonFormat;

import java.nio.charset.StandardCharsets;

/** Formats and bounds report payloads without mutating the original request or response. */
public final class BodyFormatter {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private BodyFormatter() {
    }

    public static String format(Object body, String contentType) {
        if(!ReportConfig.includePayloads()) {
            return "<omitted>";
        }
        if(body == null) {
            return "<empty>";
        }
        String value = serialize(body, contentType);
        return truncate(value.getBytes(StandardCharsets.UTF_8), ReportConfig.maxBodyBytes());
    }

    public static String truncate(byte[] bytes, int maximumBytes) {
        if(bytes.length <= maximumBytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        int end = maximumBytes;
        while(end > 0 && (bytes[end] & 0xC0) == 0x80) {
            end--;
        }
        String partial = new String(bytes, 0, end, StandardCharsets.UTF_8);
        return partial + System.lineSeparator()
                + "[TRUNCATED: displayed " + end + " of " + bytes.length + " bytes]";
    }

    private static String serialize(Object body, String contentType) {
        try {
            if(body instanceof byte[] bytes) {
                return prettyPrintString(new String(bytes, StandardCharsets.UTF_8), contentType);
            }
            if(body instanceof MessageOrBuilder message) {
                return JsonFormat.printer().includingDefaultValueFields().print(message);
            }
            if(body instanceof CharSequence characters) {
                return prettyPrintString(characters.toString(), contentType);
            }
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(body);
        } catch (Exception ignored) {
            return String.valueOf(body);
        }
    }

    private static String prettyPrintString(String value, String contentType) {
        if(contentType != null && contentType.toLowerCase().contains("json")) {
            try {
                JsonNode json = OBJECT_MAPPER.readTree(value);
                return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(json);
            } catch (Exception ignored) {
                // Preserve invalid or non-JSON content exactly as received.
            }
        }
        return value;
    }
}
