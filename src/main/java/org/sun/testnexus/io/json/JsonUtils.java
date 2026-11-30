package org.sun.testnexus.io.json;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.fasterxml.jackson.databind.type.TypeBase;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import com.google.protobuf.*;
import com.google.protobuf.util.JsonFormat;
import org.apache.commons.lang3.SerializationException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

import static java.lang.Character.isDigit;
import static java.lang.Integer.parseInt;
import static java.lang.String.format;
import static java.lang.String.valueOf;
import static java.util.Objects.requireNonNull;

public class JsonUtils {
    public static final TypeReference<List<JsonNode>> LIST_JSON_NODE_REFERENCE = new TypeReference<>() { };
    private static final Pattern SEPARATOR = Pattern.compile(valueOf(JsonPointer.SEPARATOR));
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final ConcurrentMap<Class<?>, ObjectWriter> OBJECT_WRITERS = new ConcurrentHashMap<>();
    private static final ConcurrentMap<TypeReference<?>, ObjectWriter> OBJECT_WRITERS_TYPE_REFERENCE = new ConcurrentHashMap<>();
    private static final ConcurrentMap<Class<?>, ObjectReader> OBJECT_READERS = new ConcurrentHashMap<>();
    private static final ConcurrentMap<TypeReference<?>, ObjectReader> OBJECT_READERS_WITH_TYPE_REFERENCE = new ConcurrentHashMap<>();
    private static final ConcurrentMap<JavaType, ObjectReader> OBJECT_READERS_WITH_JAVA_TYPE = new ConcurrentHashMap<>();
    private static final TypeReference<Map<String, Object>> TO_MAP_TYPE_REFERENCE = new TypeReference<>() { };

    static {
        MAPPER.registerModule(new SimpleModule());
        MAPPER.registerModule(new ParameterNamesModule());
        MAPPER.registerModule(new Jdk8Module());
        MAPPER.registerModule(new JavaTimeModule());

        MAPPER.setVisibility(
                MAPPER.getSerializationConfig()
                        .getDefaultVisibilityChecker()
                        .withFieldVisibility(JsonAutoDetect.Visibility.ANY)
                        .withGetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withSetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withCreatorVisibility(JsonAutoDetect.Visibility.ANY)
        );

        MAPPER.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
        MAPPER.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        MAPPER.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public static boolean isUnreadableNode(final JsonNode node) {
        return !isReadableNode(node);
    }

    public static boolean isReadableNode(final JsonNode node) {
        return node != null && isEitherValueOrContainer(node);
    }

    private static boolean isEitherValueOrContainer(final JsonNode node) {
        return node.isValueNode() || node.isContainerNode();
    }

    public static String writeValueAsString(final Object object) {
        try {
            return MAPPER.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            throw new SerializationException(e);
        }
    }

    public static Map<String, Object> convertValue(final Object object) {
        return MAPPER.convertValue(object, TO_MAP_TYPE_REFERENCE);
    }

    public static <T> T convertValue(final Object object, final Class<T> type) {
        return MAPPER.convertValue(object, type);
    }

    public static <T> T convertValueFrom(final Map<String, Object> map, final Class<T> type) {
        return MAPPER.convertValue(map, type);
    }

    public static <T> T convertValue(final Object object, final TypeReference<T> typeReference) {
        return MAPPER.convertValue(object, typeReference);
    }

    public static byte[] writeValueAsBytes(final Object object) {
        try {
            return MAPPER.writeValueAsBytes(object);
        } catch (JsonProcessingException e) {
            throw new SerializationException(e);
        }
    }

    public static String writeValueAsString(final Object object, final Class<?> type) {
        try {
            return writerFor(type).writeValueAsString(object);
        } catch (JsonProcessingException e) {
            throw new SerializationException(e);
        }
    }

    public static byte[] writeValueAsBytes(final Object object, final Class<?> type) {
        try {
            return writerFor(type).writeValueAsBytes(object);
        } catch (JsonProcessingException e) {
            throw new SerializationException(e);
        }
    }

    public static <K, V> Map<K, V> readValueAsMap(final byte[] data, final Class<K> key, final Class<V> value) {
        return (Map<K, V>) readValue(data, MAPPER.getTypeFactory().constructMapType(Map.class, key, value));
    }

    @SuppressWarnings("unchecked")
    public static <T> T readValue(final byte[] data, final TypeBase typeBase) {
        try {
            return (T) MAPPER.readValue(data, typeBase);
        } catch (IOException e) {
            throw new RuntimeException("could not read value " + e.getMessage(), e);
        }
    }
    public static JsonNode convertToJsonNode(final Map<Object, Object> map) {
        try {
            return MAPPER.valueToTree(map);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Could not convert To JsonNode " + e.getMessage(), e);
        }
    }

    public static <T> T readValue(final byte[] data, final Class<T> type) {
        try {
            return readerFor(type).readValue(data);
        } catch (IOException e) {
            throw new RuntimeException(format("Failed to deserialize {%s}", type.getName()), e);
        }
    }

    public static <T> T readValue(final byte[] data, final TypeReference<T> typeReference) {
        try {
            return readerFor(typeReference).readValue(data);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T readValue(final String data, final TypeReference<T> typeReference) {
        try {
            return readerFor(typeReference).readValue(data);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T readValue(final InputStream stream, final CollectionType type) {
        try {
            return readerFor(type).readValue(stream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T readValue(final InputStream stream, final Class<T> type) {
        try {
            return readerFor(type).readValue(stream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T readValue(final String data, final Class<T> type) {
        try {
            return readerFor(type).readValue(data);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> T readValue(final JsonNode jsonNode, final Class<T> type) {
        try {
            return readerFor(type).readValue(jsonNode);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static JsonNode readTree(final byte[] bytes) {
        try {
            return MAPPER.readTree(bytes);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static JsonNode readTree(final InputStream inputStream) {
        try {
            return MAPPER.readTree(inputStream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static JsonNode readTree(final String input) {
        try {
            return MAPPER.readTree(input);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static <T> JsonNode readTree(final T value) {
        try {
            return MAPPER.valueToTree(value);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException(e);
        }
    }

    public static ObjectReader readerFor(final TypeReference<?> type) {
        return OBJECT_READERS_WITH_TYPE_REFERENCE.computeIfAbsent(type, MAPPER::readerFor);
    }

    public static ObjectReader readerFor(final Class<?> type) {
        return OBJECT_READERS.computeIfAbsent(type, MAPPER::readerFor);
    }

    private static ObjectReader readerFor(final JavaType javaType) {
        return OBJECT_READERS_WITH_JAVA_TYPE.computeIfAbsent(javaType, MAPPER::readerFor);
    }

    public static ObjectWriter writerFor(final TypeReference<?> typeReference) {
        return OBJECT_WRITERS_TYPE_REFERENCE.computeIfAbsent(typeReference, MAPPER::writerFor);
    }

    public static ObjectWriter writerFor(final Class<?> type) {
        return OBJECT_WRITERS.computeIfAbsent(type, MAPPER::writerFor);
    }

    public static ObjectNode emptyJsonNode() {
        return MAPPER.createObjectNode();
    }

    public static ArrayNode emptyArrayNode() {
        return MAPPER.createArrayNode();
    }

    public static String prettyPrint(final String json) {
        return prettyPrint(readTree(json));
    }

    public static String prettyPrint(final JsonNode jsonNode) {
        try {
            return MAPPER.writer(new DefaultPrettyPrinter())
                    .writeValueAsString(jsonNode);
        } catch (IOException e) {
            throw new SerializationException(e);
        }
    }

    public static String printToJson(final MessageOrBuilder messageOrBuilder) throws InvalidProtocolBufferException {
        try {
            return JsonFormat.printer()
                    .usingTypeRegistry(
                            TypeRegistry
                                    .newBuilder()
                                    .add(StringValue.getDescriptor())
                                    .build())
                    .print(messageOrBuilder);
        } catch (InvalidProtocolBufferException e) {
            throw new InvalidProtocolBufferException(e.getMessage());
        }
    }

    public static String protobufToJson(final MessageOrBuilder messageOrBuilder) throws InvalidProtocolBufferException {
        try {
            return JsonFormat.printer()
                    .preservingProtoFieldNames()
                    .print(messageOrBuilder);
        } catch (InvalidProtocolBufferException e) {
            throw new InvalidProtocolBufferException(e.getMessage());
        }
    }

    public static String protobufToJsonWithEscaping(
            final MessageOrBuilder messageOrBuilder)
            throws InvalidProtocolBufferException {
        try {
            String json = JsonFormat.printer().print(messageOrBuilder);
            json = json.replace("\\u003c", "<");
            json = json.replace("\\u003e", ">");
            json = json.replace("\\u0026", "&");
            json = json.replace("\\u003d", "=");
            json = json.replace("\\u0027", "'");
            return json;
        } catch (InvalidProtocolBufferException e) {
            throw new InvalidProtocolBufferException(e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public static <T extends Message> T jsonToProtobuf(
            final String json,
            final Class<T> clazz) {
        try {
            if (clazz == null) {
                com.google.protobuf.Struct.Builder builder =
                        com.google.protobuf.Struct.newBuilder();
                JsonFormat.parser().ignoringUnknownFields().merge(json, builder);
                return (T) builder.build();
            }

            Message.Builder builder = (Message.Builder) clazz
                    .getMethod("newBuilder")
                    .invoke(null);

            JsonFormat.parser().ignoringUnknownFields().merge(json, builder);
            return (T) builder.build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert JSON to Protobuf", e);
        }
    }

    public static String prettyPrint(final Object object) {
        try {
            return prettyPrint(MAPPER.writeValueAsString(object));
        } catch (JsonProcessingException e) {
            throw new SerializationException(e);
        }
    }

    public static boolean isNodePresent(final JsonNode jsonNode) {
        return jsonNode != null
                && !jsonNode.isNull()
                && !jsonNode.isMissingNode();
    }

    public static JsonNode extractProperty(final JsonNode jsonNode, final String propertyPointer) {
        JsonNode propertyNode = jsonNode.at(propertyPointer);
        return isNodePresent(propertyNode) ? propertyNode : null;
    }

    public static JsonNode readPath(final JsonNode jsonNode, final String propertyPath) {
        return readPath(jsonNode, 0, SEPARATOR.split(propertyPath));
    }

    public static JsonNode readPath(final JsonNode jsonNode, final String... propertyPath) {
        return readPath(jsonNode, 0, propertyPath);
    }

    public static JsonNode readPath(final JsonNode jsonNode, final int pathOffset, final String... propertyPath) {
        return JsonNodePropertyReader.readPath(jsonNode, pathOffset, propertyPath);
    }

    public static List<BeanPropertyDefinition> getAllJsonPropertiesOf(final Class<?> aClass) {
        JavaType javaType = MAPPER.getTypeFactory().constructType(aClass);
        BeanDescription beanDescription = MAPPER
                .getSerializationConfig()
                .introspect(javaType);
        return beanDescription.findProperties();
    }

    public static <N extends JsonNode> N filterTree(final N root, final Filter filter) {
        requireNonNull(root, "Root node can't be null.");
        requireNonNull(filter, "Filter can't be null.");
        return FilterTree.using(root, filter);
    }



    static final class JsonNodePropertyReader {

        private JsonNodePropertyReader() {
        }

        static JsonNode readPath(
                final JsonNode jsonNode,
                final int offset,
                final String... path) {
            JsonNode current = jsonNode;
            JsonNode previous;

            for (int i = offset; i < path.length; i++) {
                String property = path[i];
                if (property.isEmpty()) {
                    continue;
                }

                previous = current;
                current = fromProperty(current, property);

                if (current.isMissingNode()) {
                    current = fromProperty(previous, capitalize(property));
                }
            }

            return current;
        }

        private static JsonNode fromProperty(
                final JsonNode current,
                final String property) {
            JsonNode node = MissingNode.getInstance();

            if (current.isObject()) {
                node = current.path(property);
            } else if (current.isArray()
                    && !property.isEmpty()
                    && isDigit(property.charAt(0))) {
                node = current.path(parseInt(property));
            }

            return node;
        }

        private static String capitalize(final String value) {
            if (value == null || value.isEmpty()) {
                return value;
            }
            return Character.toUpperCase(value.charAt(0)) + value.substring(1);
        }
    }

    private static final class FilterTree {

        private FilterTree() {
        }

        static <N extends JsonNode> N using(
                final N root,
                final Filter filter) {
            if (root.isObject()) {
                filterObjectRecursively(root, filter);
            } else if (root.isArray()) {
                filterArrayRecursively(root, filter);
            }
            return root;
        }

        private static <N extends JsonNode> void filterArrayRecursively(
                final N parent,
                final Filter filter) {
            int i = 0;
            Iterator<JsonNode> iterator = parent.elements();

            while (iterator.hasNext()) {
                JsonNode child = iterator.next();
                boolean filterApplicable = filter.filter(parent, null, i++, child);

                if (filterApplicable) {
                    iterator.remove();
                } else {
                    using(child, filter);
                }
            }
        }

        private static <N extends JsonNode> void filterObjectRecursively(
                final N parent,
                final Filter filter) {
            Iterator<Map.Entry<String, JsonNode>> iterator = parent.fields();

            while (iterator.hasNext()) {
                Map.Entry<String, JsonNode> entry = iterator.next();
                String property = entry.getKey();
                JsonNode child = entry.getValue();

                boolean filterApplicable = filter.filter(parent, property, -1, child);

                if (filterApplicable) {
                    iterator.remove();
                } else {
                    using(child, filter);
                }
            }
        }
    }

    public static class SerializationException extends RuntimeException {
        public SerializationException(final Throwable cause) {
            super(cause);
        }
    }

    @FunctionalInterface
    public interface Filter {
        boolean filter(JsonNode parent, String property, int index, JsonNode child);
    }

}
