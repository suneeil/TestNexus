package org.sun.testnexus.io.yaml;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Utility methods for serializing, deserializing, and inspecting YAML data. */
public final class YamlUtils {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(createYamlFactory());
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private static final ConcurrentMap<Class<?>, ObjectReader> OBJECT_READERS = new ConcurrentHashMap<>();
    private static final ConcurrentMap<Class<?>, ObjectWriter> OBJECT_WRITERS = new ConcurrentHashMap<>();


    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() { };

    private YamlUtils() {
    }

    static {
        //Configuring YAML mapper
        YAML_MAPPER.registerModule(new ParameterNamesModule());
        YAML_MAPPER.registerModule(new Jdk8Module());
        YAML_MAPPER.registerModule(new JavaTimeModule());
        YAML_MAPPER.setVisibility(YAML_MAPPER.getSerializationConfig().getDefaultVisibilityChecker()
                        .withFieldVisibility(JsonAutoDetect.Visibility.ANY)
                        .withGetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withSetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withCreatorVisibility(JsonAutoDetect.Visibility.ANY));
        YAML_MAPPER.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
        YAML_MAPPER.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        YAML_MAPPER.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

        //Configuring JSON mapper for conversion
        JSON_MAPPER.registerModule(new ParameterNamesModule());
        JSON_MAPPER.registerModule(new Jdk8Module());
        JSON_MAPPER.registerModule(new JavaTimeModule());
        JSON_MAPPER.setVisibility(JSON_MAPPER.getSerializationConfig().getDefaultVisibilityChecker()
                        .withFieldVisibility(JsonAutoDetect.Visibility.ANY)
                        .withGetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withSetterVisibility(JsonAutoDetect.Visibility.NONE)
                        .withCreatorVisibility(JsonAutoDetect.Visibility.ANY));
        JSON_MAPPER.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
        JSON_MAPPER.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        JSON_MAPPER.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    private static YAMLFactory createYamlFactory() {
        return YAMLFactory.builder()
                .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
                .enable(YAMLGenerator.Feature.INDENT_ARRAYS_WITH_INDICATOR)
                .build();
    }

    public static String writeValueAsString(final Object value) {
        try {
            return value == null
                    ? YAML_MAPPER.writeValueAsString(null)
                    : writerFor(value.getClass()).writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new YamlSerializationException("Failed to serialize value as YAML", e);
        }
    }

    public static byte[] writeValueAsBytes(final Object value) {
        try {
            return value == null
                    ? YAML_MAPPER.writeValueAsBytes(null)
                    : writerFor(value.getClass()).writeValueAsBytes(value);
        } catch (JsonProcessingException e) {
            throw new YamlSerializationException("Failed to serialize value as YAML", e);
        }
    }

    public static <T> T readValue(final String yaml, final Class<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw deserializationException(type, e);
        }
    }

    public static <T> T readValue(final byte[] yaml, final Class<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw deserializationException(type, e);
        }
    }

    public static <T> T readValue(final InputStream yaml, final Class<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw deserializationException(type, e);
        }
    }

    public static <T> T readValue(final String yaml, final TypeReference<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to deserialize YAML", e);
        }
    }

    public static <T> T readValue(final byte[] yaml, final TypeReference<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to deserialize YAML", e);
        }
    }

    public static <T> T readValue(final InputStream yaml, final TypeReference<T> type) {
        try {
            return readerFor(type).readValue(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to deserialize YAML", e);
        }
    }

    public static <T> List<T> readValueAsList(final String yaml, final Class<T> elementType) {
        try {
            return YAML_MAPPER.readValue(
                    yaml,
                    YAML_MAPPER.getTypeFactory().constructCollectionType(List.class, elementType));
        } catch (IOException e) {
            throw new YamlSerializationException(
                    "Failed to deserialize YAML list of " + elementType.getName(), e);
        }
    }

    public static <K, V> Map<K, V> readValueAsMap(final String yaml,
                                                   final Class<K> keyType,
                                                   final Class<V> valueType) {
        try {
            return YAML_MAPPER.readValue(
                    yaml,
                    YAML_MAPPER.getTypeFactory().constructMapType(Map.class, keyType, valueType));
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to deserialize YAML map", e);
        }
    }

    public static Map<String, Object> readValueAsMap(final String yaml) {
        return readValue(yaml, MAP_TYPE);
    }

    public static JsonNode readTree(final String yaml) {
        try {
            return YAML_MAPPER.readTree(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to read YAML tree", e);
        }
    }

    public static JsonNode readTree(final byte[] yaml) {
        try {
            return YAML_MAPPER.readTree(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to read YAML tree", e);
        }
    }

    public static JsonNode readTree(final InputStream yaml) {
        try {
            return YAML_MAPPER.readTree(yaml);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to read YAML tree", e);
        }
    }

    public static <T> T convertValue(final Object value, final Class<T> type) {
        return YAML_MAPPER.convertValue(value, type);
    }

    public static <T> T convertValue(final Object value, final TypeReference<T> type) {
        return YAML_MAPPER.convertValue(value, type);
    }

    public static <T> List<T> readAllDocuments(final String yaml, final Class<T> type) {
        try (MappingIterator<T> documents = readerFor(type).readValues(yaml)) {
            return documents.readAll();
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to read multi-document YAML", e);
        }
    }

    /** Serializes each value as a separate YAML document. */
    public static String writeAllDocuments(final Iterable<?> documents) {
        if (documents == null) {
            throw new IllegalArgumentException("Documents cannot be null");
        }

        StringBuilder yaml = new StringBuilder();
        for (Object document : documents) {
            yaml.append("---\n");
            yaml.append(writeValueAsString(document));
            if (!yaml.isEmpty() && yaml.charAt(yaml.length() - 1) != '\n') {
                yaml.append('\n');
            }
        }
        return yaml.toString();
    }


    public static String jsonToYaml(final String json) {
        try{
            JsonNode jsonNode = JSON_MAPPER.readTree(json);
            return YAML_MAPPER.writeValueAsString(jsonNode);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to convert JSON to YAML", e);
        }
    }

    public static String yamlToJson(final String yaml) {
        try{
            JsonNode yamlNode = YAML_MAPPER.readTree(yaml);
            return JSON_MAPPER.writeValueAsString(yamlNode);
        } catch (IOException e) {
            throw new YamlSerializationException("Failed to convert YAML to JSON", e);
        }
    }

    public static ObjectReader readerFor(final Class<?> type) {
        return OBJECT_READERS.computeIfAbsent(type, YAML_MAPPER::readerFor);
    }

    public static ObjectReader readerFor(final TypeReference<?> typeReference) {
        return YAML_MAPPER.readerFor(typeReference);
    }


    public static ObjectWriter writerFor(final Class<?> type) {
        return OBJECT_WRITERS.computeIfAbsent(type, YAML_MAPPER::writerFor);
    }

    public static ObjectWriter writerFor(final TypeReference<?> typeReference) {
        return YAML_MAPPER.writerFor(typeReference);
    }

    private static YamlSerializationException deserializationException(
            final Class<?> type,
            final IOException cause) {
        return new YamlSerializationException(
                "Failed to deserialize YAML as " + type.getName(), cause);
    }

    public static final class YamlSerializationException extends RuntimeException {
        public YamlSerializationException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}
