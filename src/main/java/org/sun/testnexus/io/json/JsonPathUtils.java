package org.sun.testnexus.io.json;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import com.jayway.jsonpath.PathNotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import static java.lang.String.format;

/**
 * Utility class for working with JSON data using Jayway JsonPath library.
 */
public abstract class JsonPathUtils {

    // Shared ObjectMapper for type conversions (thread-safe)
    private static final ObjectMapper MAPPER = new ObjectMapper();

    // JsonPath compiled path cache for performance
    private static final ConcurrentMap<String, JsonPath> COMPILED_JSON_PATHS =
            new ConcurrentHashMap<>();

    // JsonPath configuration with default options
    private static final Configuration JSON_PATH_CONFIGURATION =
            Configuration.defaultConfiguration()
                    .addOptions(Option.DEFAULT_PATH_LEAF_TO_NULL)
                    .addOptions(Option.SUPPRESS_EXCEPTIONS);

    /** Reads a value from a JSON string using a JsonPath expression. */
    public static <T> T readJsonPath(final String json, final String jsonPath) {
        try {
            return JsonPath.read(json, jsonPath);
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to read JsonPath: %s", jsonPath), e);
        }
    }

    /** Reads a value from a JSON string using a JsonPath expression and converts to the specified type. */
    public static <T> T readJsonPath(final String json,
                                     final String jsonPath,
                                     final Class<T> type) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            return MAPPER.convertValue(result, type);
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to read JsonPath: %s to type %s", jsonPath, type.getName()), e);
        }
    }

    /** Reads a value from an object using a JsonPath expression. */
    public static <T> T readJsonPath(final Object object, final String jsonPath) {
        try {
            Map<String, Object> map = convertObjectToMap(object);
            return JsonPath.read(map, jsonPath);
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in object", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to read JsonPath: %s from object", jsonPath), e);
        }
    }

    /** Reads a value from an object using a JsonPath expression and converts to the specified type. */
    public static <T> T readJsonPath(final Object object,
                                     final String jsonPath,
                                     final Class<T> type) {
        try {
            Map<String, Object> map = convertObjectToMap(object);
            Object result = JsonPath.read(map, jsonPath);
            return MAPPER.convertValue(result, type);
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in object", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to read JsonPath: %s to type %s", jsonPath, type.getName()), e);
        }
    }

    /** Reads a list of values from a JSON string using a JsonPath expression. */
    public static <T> List<T> readJsonPathList(final String json,
                                               final String jsonPath,
                                               final Class<T> type) {
        try {
            List<?> resultList = JsonPath.read(json, jsonPath);
            List<T> typedList = new ArrayList<>();
            for (Object item : resultList) {
                typedList.add(MAPPER.convertValue(item, type));
            }
            return typedList;
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (ClassCastException e) {
            throw new RuntimeException(format("JsonPath result is not a list: %s", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to read JsonPath list: %s", jsonPath), e);
        }
    }

    /** Reads a list of values from an object using a JsonPath expression. */
    public static <T> List<T> readJsonPathList(final Object object,
                                               final String jsonPath,
                                               final Class<T> type) {
        try {
            Map<String, Object> map = convertObjectToMap(object);
            List<?> resultList = JsonPath.read(map, jsonPath);
            List<T> typedList = new ArrayList<>();
            for (Object item : resultList) {
                typedList.add(MAPPER.convertValue(item, type));
            }
            return typedList;
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in object", jsonPath), e);
        } catch (ClassCastException e) {
            throw new RuntimeException(format("JsonPath result is not a list: %s", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to read JsonPath list: %s from object", jsonPath), e);
        }
    }

    // ================================
    // JsonPath Test Operations
    // ================================

    /** Tests if a JsonPath expression matches any values in a JSON string. */
    public static boolean testJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof Iterable) {
                return ((Iterable<?>) result).iterator().hasNext();
            }
            return result != null;
        } catch (PathNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Tests if a JsonPath expression matches any values in an object. */
    public static boolean testJsonPath(final Object object, final String jsonPath) {
        try {
            Map<String, Object> map = convertObjectToMap(object);
            Object result = JsonPath.read(map, jsonPath);
            if (result instanceof Iterable) {
                return ((Iterable<?>) result).iterator().hasNext();
            }
            return result != null;
        } catch (PathNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Tests if a JsonPath expression with a filter matches any values. */
    public static boolean testJsonPathFilter(final Object object, final String jsonPath) {
        return testJsonPath(object, jsonPath);
    }

    /** Checks if a JsonPath exists in the JSON/object without throwing exceptions. */
    public static boolean jsonPathExists(final String json, final String jsonPath) {
        try {
            JsonPath.read(json, jsonPath);
            return true;
        } catch (PathNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    // ================================
    // JsonPath Write/Update Operations
    // ================================

    /** Sets a value at the specified JsonPath in a JSON string. */
    public static String setJsonPath(final String json,
                                     final String jsonPath,
                                     final Object value) {
        try {
            DocumentContext context = JsonPath.parse(json);
            context.set(jsonPath, value);
            return context.jsonString();
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to set JsonPath: %s with value: %s", jsonPath, value), e);
        }
    }

    /** Adds a value to an array at the specified JsonPath. */
    public static String addToJsonPath(final String json,
                                       final String jsonPath,
                                       final Object value) {
        try {
            DocumentContext context = JsonPath.parse(json);
            context.add(jsonPath, value);
            return context.jsonString();
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to add to JsonPath: %s with value: %s", jsonPath, value), e);
        }
    }

    /** Adds a key-value pair to an object at the specified JsonPath. */
    public static String putJsonPath(final String json,
                                     final String jsonPath,
                                     final String key,
                                     final Object value) {
        try {
            DocumentContext context = JsonPath.parse(json);
            context.put(jsonPath, key, value);
            return context.jsonString();
        } catch (Exception e) {
            throw new RuntimeException(
                    format("Failed to put JsonPath: %s with key: %s and value: %s",
                            jsonPath, key, value), e);
        }
    }

    /** Deletes values at the specified JsonPath from a JSON string. */
    public static String deleteJsonPath(final String json, final String jsonPath) {
        try {
            DocumentContext context = JsonPath.parse(json);
            context.delete(jsonPath);
            return context.jsonString();
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to delete JsonPath: %s", jsonPath), e);
        }
    }

    // ================================
    // Batch Operations
    // ================================

    /** Reads multiple JsonPath expressions from a JSON string and returns a map of results. */
    public static Map<String, Object> readMultipleJsonPaths(final String json,
                                                            final List<String> jsonPaths) {
        Map<String, Object> results = new ConcurrentHashMap<>();
        DocumentContext context = JsonPath.parse(json);

        for (String jsonPath : jsonPaths) {
            try {
                Object value = context.read(jsonPath);
                results.put(jsonPath, value);
            } catch (PathNotFoundException e) {
                results.put(jsonPath, null);
            } catch (Exception e) {
                results.put(jsonPath, null);
            }
        }

        return results;
    }

    // ================================
    // Performance Optimization
    // ================================

    /** Reads a value from JSON using a compiled (cached) JsonPath for better performance. */
    public static <T> T readJsonPathCompiled(final String json, final String jsonPath) {
        try {
            JsonPath compiledPath = COMPILED_JSON_PATHS.computeIfAbsent(jsonPath, JsonPath::compile);
            return compiledPath.read(json);
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to read compiled JsonPath: %s", jsonPath), e);
        }
    }

    /** Clears the compiled JsonPath cache. */
    public static void clearJsonPathCache() {
        COMPILED_JSON_PATHS.clear();
    }

    // ================================
    // Type-Safe Reading
    // ================================

    /** Reads a value as a Map from a JsonPath expression. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> readJsonPathAsMap(final String json,
                                                        final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof Map) {
                return (Map<String, Object>) result;
            }
            return MAPPER.convertValue(result, new TypeReference<Map<String, Object>>() { });
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to read JsonPath as Map: %s", jsonPath), e);
        }
    }

    // ================================
    // Aggregation Operations
    // ================================

    /** Counts the number of elements matching a JsonPath expression. */
    public static int countJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof List) {
                return ((List<?>) result).size();
            } else if (result != null) {
                return 1;
            }
            return 0;
        } catch (PathNotFoundException e) {
            return 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Computes the sum of numeric values at a JsonPath expression. */
    public static double sumJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof List) {
                List<?> list = (List<?>) result;
                return list.stream()
                        .filter(item -> item instanceof Number)
                        .mapToDouble(item -> ((Number) item).doubleValue())
                        .sum();
            } else if (result instanceof Number) {
                return ((Number) result).doubleValue();
            }
            return 0.0;
        } catch (PathNotFoundException e) {
            return 0.0;
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to sum JsonPath: %s", jsonPath), e);
        }
    }

    /** Finds the minimum numeric value at a JsonPath expression. */
    public static double minJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof List) {
                List<?> list = (List<?>) result;
                return list.stream()
                        .filter(item -> item instanceof Number)
                        .mapToDouble(item -> ((Number) item).doubleValue())
                        .min()
                        .orElse(Double.MAX_VALUE);
            } else if (result instanceof Number) {
                return ((Number) result).doubleValue();
            }
            return Double.MAX_VALUE;
        } catch (PathNotFoundException e) {
            return Double.MAX_VALUE;
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to find min JsonPath: %s", jsonPath), e);
        }
    }

    /** Finds the maximum numeric value at a JsonPath expression. */
    public static double maxJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof List) {
                List<?> list = (List<?>) result;
                return list.stream()
                        .filter(item -> item instanceof Number)
                        .mapToDouble(item -> ((Number) item).doubleValue())
                        .max()
                        .orElse(Double.MIN_VALUE);
            } else if (result instanceof Number) {
                return ((Number) result).doubleValue();
            }
            return Double.MIN_VALUE;
        } catch (PathNotFoundException e) {
            return Double.MIN_VALUE;
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to find max JsonPath: %s", jsonPath), e);
        }
    }

    /** Computes the average of numeric values at a JsonPath expression. */
    public static double averageJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            if (result instanceof List) {
                List<?> list = (List<?>) result;
                return list.stream()
                        .filter(item -> item instanceof Number)
                        .mapToDouble(item -> ((Number) item).doubleValue())
                        .average()
                        .orElse(0.0);
            } else if (result instanceof Number) {
                return ((Number) result).doubleValue();
            }
            return 0.0;
        } catch (PathNotFoundException e) {
            return 0.0;
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to compute average JsonPath: %s", jsonPath), e);
        }
    }

    // ================================
    // Utility Methods
    // ================================

    /** Extracts and pretty prints a subset of JSON at the specified JsonPath. */
    public static String prettyPrintJsonPath(final String json, final String jsonPath) {
        try {
            Object result = JsonPath.read(json, jsonPath);
            String resultJson = MAPPER.writeValueAsString(result);
            return MAPPER.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(MAPPER.readTree(resultJson));
        } catch (PathNotFoundException e) {
            throw new RuntimeException(format("JsonPath not found: %s in JSON", jsonPath), e);
        } catch (Exception e) {
            throw new RuntimeException(format("Failed to pretty print JsonPath: %s", jsonPath), e);
        }
    }

    /** Creates a DocumentContext for advanced JsonPath operations. */
    public static DocumentContext createJsonPathContext(final String json) {
        try {
            return JsonPath.parse(json, JSON_PATH_CONFIGURATION);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create JsonPath context", e);
        }
    }

    /** Creates a DocumentContext from an object for advanced JsonPath operations. */
    public static DocumentContext createJsonPathContext(final Object object) {
        try {
            String json = MAPPER.writeValueAsString(object);
            return JsonPath.parse(json, JSON_PATH_CONFIGURATION);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create JsonPath context from object", e);
        }
    }

    /** Helper method to convert an object to a Map for JsonPath operations. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> convertObjectToMap(final Object object) {
        if (object instanceof Map) {
            return (Map<String, Object>) object;
        }
        return MAPPER.convertValue(object, new TypeReference<Map<String, Object>>() { });
    }
}

