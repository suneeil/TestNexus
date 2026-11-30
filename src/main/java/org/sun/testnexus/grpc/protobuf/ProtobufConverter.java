package org.sun.testnexus.grpc.protobuf;


import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.Message;
import com.google.protobuf.Struct;
import com.google.protobuf.util.JsonFormat;
import lombok.extern.slf4j.Slf4j;
import org.sun.testnexus.io.json.JsonUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe utility for converting between POJOs, JSON, and Protobuf messages.
 */
@Slf4j
public abstract class ProtobufConverter {

    // Thread-safe cache for builder methods to avoid repeated reflection
    private static final ConcurrentHashMap<Class<?>, Method> BUILDER_METHOD_CACHE =
            new ConcurrentHashMap<>();

    // Thread-safe JsonFormat instances
    private static final JsonFormat.Parser JSON_PARSER =
            JsonFormat.parser().ignoringUnknownFields();

    private static final JsonFormat.Printer JSON_PRINTER =
            JsonFormat.printer().preservingProtoFieldNames();

    // Private constructor to prevent instantiation
    private ProtobufConverter() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    // ========================================
    // POJO to Protobuf Conversion
    // ========================================

    /**
     * Converts a POJO to a Protobuf message using standard JSON serialization.
     */
    public static <T extends Message> T toProtobuf(
            Object pojo,
            Class<T> protobufClass) {

        return toProtobuf(pojo, protobufClass, null);
    }

    /**
     * Converts a POJO to a Protobuf message using a custom field mapper.
     */
    public static <T extends Message> T toProtobuf(
            Object pojo,
            Class<T> protobufClass,
            ProtobufMapper mapper) {

        validateNotNull(pojo, "POJO cannot be null");
        validateNotNull(protobufClass, "Protobuf class cannot be null");

        try {
            String json;

            if (mapper != null) {
                // Use custom mapper
                Map<String, Object> fields = mapper.mapToProtobufFields(pojo);
                json = JsonUtils.writeValueAsString(fields);
            } else {
                // Standard POJO to JSON conversion
                json = JsonUtils.writeValueAsString(pojo);
            }

            return jsonToProtobuf(json, protobufClass);

        } catch (Exception e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to convert POJO to Protobuf [%s]: %s",
                            protobufClass.getSimpleName(),
                            e.getMessage()),
                    e);
        }
    }

    /**
     * Converts a list of POJOs to a list of Protobuf messages.
     */
    public static <T extends Message> List<T> toProtobufList(
            List<?> pojos,
            Class<T> protobufClass) {

        validateNotNull(pojos, "POJO list cannot be null");
        validateNotNull(protobufClass, "Protobuf class cannot be null");

        List<T> result = new ArrayList<>(pojos.size());

        for (int i = 0; i < pojos.size(); i++) {
            try {
                result.add(toProtobuf(pojos.get(i), protobufClass));
            } catch (Exception e) {
                throw new ProtobufConversionException(
                        String.format(
                                "Failed to convert list element at index %d: %s",
                                i,
                                e.getMessage()),
                        e);
            }
        }

        return result;
    }

    // ========================================
    // Protobuf to POJO Conversion
    // ========================================

    /**
     * Converts a Protobuf message to a POJO using standard JSON deserialization.
     */
    public static <T> T fromProtobuf(
            Message protobuf,
            Class<T> pojoClass) {

        return fromProtobuf(protobuf, pojoClass, null);
    }

    /**
     * Converts a Protobuf message to a POJO using an optional custom field mapper.
     */
    public static <T> T fromProtobuf(
            Message protobuf,
            Class<T> pojoClass,
            ProtobufMapper mapper) {

        validateNotNull(protobuf, "Protobuf message cannot be null");
        validateNotNull(pojoClass, "POJO class cannot be null");

        try {
            // Try custom mapper first
            if (mapper != null) {
                T customResult = mapper.mapFromProtobuf(protobuf, pojoClass);

                if (customResult != null) {
                    return customResult;
                }
            }

            // Fall back to standard JSON conversion
            String json = protobufToJson(protobuf);
            return JsonUtils.readValue(json, pojoClass);

        } catch (Exception e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to convert Protobuf to POJO [%s]: %s",
                            pojoClass.getSimpleName(),
                            e.getMessage()),
                    e);
        }
    }

    /**
     * Converts a list of Protobuf messages to a list of POJOs.
     */
    public static <T> List<T> fromProtobufList(
            List<? extends Message> protobufs,
            Class<T> pojoClass) {

        validateNotNull(protobufs, "Protobuf list cannot be null");
        validateNotNull(pojoClass, "POJO class cannot be null");

        List<T> result = new ArrayList<>(protobufs.size());

        for (int i = 0; i < protobufs.size(); i++) {
            try {
                result.add(fromProtobuf(protobufs.get(i), pojoClass));
            } catch (Exception e) {
                throw new ProtobufConversionException(
                        String.format(
                                "Failed to convert list element at index %d: %s",
                                i,
                                e.getMessage()),
                        e);
            }
        }

        return result;
    }

    // ========================================
    // JSON to Protobuf Conversion
    // ========================================

    /**
     * Converts a JSON string to a Protobuf message.
     */
    public static <T extends Message> T jsonToProtobuf(
            String json,
            Class<T> protobufClass) {

        validateNotNull(json, "JSON cannot be null");

        if (json.trim().isEmpty()) {
            throw new IllegalArgumentException("JSON cannot be empty");
        }

        validateNotNull(protobufClass, "Protobuf class cannot be null");

        try {
            Message.Builder builder = getBuilderForClass(protobufClass);

            JSON_PARSER.merge(json, builder);

            return protobufClass.cast(builder.build());

        } catch (InvalidProtocolBufferException e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to parse JSON to Protobuf [%s]: %s",
                            protobufClass.getSimpleName(),
                            e.getMessage()),
                    e);

        } catch (Exception e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to convert JSON to Protobuf [%s]: %s",
                            protobufClass.getSimpleName(),
                            e.getMessage()),
                    e);
        }
    }

    // ========================================
    // Protobuf to JSON Conversion
    // ========================================

    /**
     * Converts a Protobuf message to a JSON string with preserved field names.
     */
    public static String protobufToJson(Message protobuf) {

        validateNotNull(protobuf, "Protobuf message cannot be null");

        try {
            return JSON_PRINTER.print(protobuf);
        } catch (InvalidProtocolBufferException e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to convert Protobuf to JSON: %s",
                            e.getMessage()),
                    e);
        }
    }

    // ========================================
    // Google Struct Conversion
    // ========================================

    /**
     * Converts a POJO to a Google Protobuf Struct.
     */
    public static Struct toStruct(Object pojo) {

        validateNotNull(pojo, "POJO cannot be null");

        try {
            String json = JsonUtils.writeValueAsString(pojo);
            return jsonToStruct(json);

        } catch (Exception e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to convert POJO to Struct: %s",
                            e.getMessage()),
                    e);
        }
    }

    /**
     * Converts a JSON string to a Google Protobuf Struct.
     */
    public static Struct jsonToStruct(String json) {
        return jsonToProtobuf(json, Struct.class);
    }

    /**
     * Converts a Google Protobuf Struct to a POJO.
     */
    public static <T> T fromStruct(
            Struct struct,
            Class<T> pojoClass) {

        return fromProtobuf(struct, pojoClass);
    }

    // ========================================
    // Internal Helper Methods
    // ========================================

    /**
     * Gets a Protobuf message builder using cached reflection.
     */
    @SuppressWarnings("unchecked")
    private static <T extends Message> Message.Builder getBuilderForClass(
            Class<T> protobufClass) throws Exception {

        Method builderMethod = BUILDER_METHOD_CACHE.computeIfAbsent(
                protobufClass,
                clazz -> {
                    try {
                        return clazz.getMethod("newBuilder");
                    } catch (NoSuchMethodException e) {
                        throw new ProtobufConversionException(
                                String.format(
                                        "Class %s does not have a newBuilder() method",
                                        clazz.getSimpleName()),
                                e);
                    }
                });

        return (Message.Builder) builderMethod.invoke(null);
    }

    /**
     * Validates that an object is not null.
     */
    private static void validateNotNull(
            Object obj,
            String message) {

        if (obj == null) {
            throw new IllegalArgumentException(message);
        }
    }
}
