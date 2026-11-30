package org.sun.testnexus.grpc.protobuf;

import com.google.protobuf.Descriptors;
import com.google.protobuf.Message;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Testing-specific utility for working with Protobuf messages in test automation.
 */
@Slf4j
public abstract class ProtobufTestHelper {

    // Thread-safe cache for builder methods
    private static final ConcurrentHashMap<Class<?>, Method> BUILDER_METHOD_CACHE =
            new ConcurrentHashMap<>();

    // Private constructor to prevent instantiation
    private ProtobufTestHelper() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    // ========================================
    // Deep Equality and Comparison
    // ========================================

    /**
     * Performs a deep equality check between two Protobuf messages.
     */
    public static boolean deepEquals(Message expected, Message actual) {
        if (expected == null && actual == null) {
            return true;
        }

        if (expected == null || actual == null) {
            return false;
        }

        return expected.equals(actual);
    }

    /**
     * Finds differences between two Protobuf messages at the field level.
     */
    public static Map<String, FieldDifference> findDifferences(
            Message expected,
            Message actual) {

        validateNotNull(expected, "Expected message cannot be null");
        validateNotNull(actual, "Actual message cannot be null");

        if (!expected.getClass().equals(actual.getClass())) {
            throw new IllegalArgumentException(
                    String.format(
                            "Cannot compare different message types: %s vs %s",
                            expected.getClass().getSimpleName(),
                            actual.getClass().getSimpleName()));
        }

        Map<String, FieldDifference> differences = new HashMap<>();

        for (Map.Entry<Descriptors.FieldDescriptor, Object> entry :
                expected.getAllFields().entrySet()) {

            Descriptors.FieldDescriptor field = entry.getKey();
            Object expectedValue = entry.getValue();
            Object actualValue = actual.getField(field);

            if (!areValuesEqual(expectedValue, actualValue)) {
                differences.put(
                        field.getName(),
                        new FieldDifference(expectedValue, actualValue));
            }
        }

        // Check for fields present in actual but not in expected
        for (Map.Entry<Descriptors.FieldDescriptor, Object> entry :
                actual.getAllFields().entrySet()) {

            Descriptors.FieldDescriptor field = entry.getKey();

            if (!expected.hasField(field)) {
                differences.put(
                        field.getName(),
                        new FieldDifference(null, entry.getValue()));
            }
        }

        return differences;
    }

    /**
     * Checks if two field values are equal, handling different types correctly.
     */
    private static boolean areValuesEqual(Object expected, Object actual) {
        if (expected == null && actual == null) {
            return true;
        }

        if (expected == null || actual == null) {
            return false;
        }

        if (expected instanceof Message && actual instanceof Message) {
            return deepEquals((Message) expected, (Message) actual);
        }

        return expected.equals(actual);
    }

    // ========================================
    // Test Data Builder Pattern
    // ========================================

    /**
     * Builds a Protobuf message using a fluent builder pattern.
     */
    @SuppressWarnings("unchecked")
    public static <T extends Message> T buildMessage(
            Class<T> messageClass,
            Consumer<Message.Builder> builderConfig) {

        validateNotNull(messageClass, "Message class cannot be null");
        validateNotNull(builderConfig, "Builder configuration cannot be null");

        try {
            Message.Builder builder = getBuilderForClass(messageClass);
            builderConfig.accept(builder);

            return (T) builder.build();

        } catch (Exception e) {
            throw new ProtobufConversionException(
                    String.format(
                            "Failed to build message [%s]: %s",
                            messageClass.getSimpleName(),
                            e.getMessage()),
                    e);
        }
    }

    /**
     * Creates a list of Protobuf messages using builder configurations.
     */
    @SafeVarargs
    public static <T extends Message> List<T> buildMessages(
            Class<T> messageClass,
            Consumer<Message.Builder>... builderConfigs) {

        validateNotNull(messageClass, "Message class cannot be null");
        validateNotNull(builderConfigs, "Builder configurations cannot be null");

        List<T> messages = new ArrayList<>();

        for (Consumer<Message.Builder> config : builderConfigs) {
            messages.add(buildMessage(messageClass, config));
        }

        return messages;
    }

    // ========================================
    // Message Inspection
    // ========================================

    /**
     * Gets all field names from a Protobuf message.
     */
    public static List<String> getFieldNames(Message message) {
        validateNotNull(message, "Message cannot be null");

        return message.getDescriptorForType()
                .getFields()
                .stream()
                .map(Descriptors.FieldDescriptor::getName)
                .collect(Collectors.toList());
    }

    /**
     * Gets all fields and their values from a Protobuf message as a map.
     */
    public static Map<String, Object> getAllFields(Message message) {
        validateNotNull(message, "Message cannot be null");

        Map<String, Object> fields = new HashMap<>();

        for (Map.Entry<Descriptors.FieldDescriptor, Object> entry :
                message.getAllFields().entrySet()) {

            fields.put(
                    entry.getKey().getName(),
                    entry.getValue());
        }

        return fields;
    }

    /**
     * Gets the value of a specific field from a Protobuf message.
     */
    public static Object getFieldValue(
            Message message,
            String fieldName) {

        validateNotNull(message, "Message cannot be null");
        validateNotNull(fieldName, "Field name cannot be null");

        if (fieldName.trim().isEmpty()) {
            throw new IllegalArgumentException("Field name cannot be empty");
        }

        Descriptors.FieldDescriptor field =
                message.getDescriptorForType().findFieldByName(fieldName);

        if (field == null) {
            log.warn(
                    "Field '{}' not found in message type '{}'",
                    fieldName,
                    message.getClass().getSimpleName());

            return null;
        }

        return message.hasField(field)
                ? message.getField(field)
                : null;
    }

    /**
     * Pretty prints a Protobuf message for debugging.
     */
    public static String prettyPrint(Message message) {
        validateNotNull(message, "Message cannot be null");

        return message.toString();
    }

    /**
     * Checks if a Protobuf message has any fields set.
     */
    public static boolean hasAnyFieldSet(Message message) {
        validateNotNull(message, "Message cannot be null");

        return !message.getAllFields().isEmpty();
    }

    // ========================================
    // Internal Helper Methods
    // ========================================

    /**
     * Gets a Protobuf message builder using cached reflection.
     */
    @SuppressWarnings("unchecked")
    private static <T extends Message> Message.Builder getBuilderForClass(
            Class<T> messageClass) throws Exception {

        Method builderMethod = BUILDER_METHOD_CACHE.computeIfAbsent(
                messageClass,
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
    private static void validateNotNull(Object obj, String message) {
        if (obj == null) {
            throw new IllegalArgumentException(message);
        }
    }

    // ========================================
    // Inner Classes
    // ========================================

    /**
     * Represents a difference between two field values.
     */
    public static class FieldDifference {

        private final Object expectedValue;
        private final Object actualValue;

        /**
         * Creates a new field difference.
         */
        public FieldDifference(
                Object expectedValue,
                Object actualValue) {

            this.expectedValue = expectedValue;
            this.actualValue = actualValue;
        }

        /**
         * Gets the expected field value.
         */
        public Object getExpectedValue() {
            return expectedValue;
        }

        /**
         * Gets the actual field value.
         */
        public Object getActualValue() {
            return actualValue;
        }

        @Override
        public String toString() {
            return String.format(
                    "Expected: %s, Actual: %s",
                    expectedValue,
                    actualValue);
        }
    }
}
