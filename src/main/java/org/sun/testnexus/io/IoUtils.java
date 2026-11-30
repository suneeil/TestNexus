package org.sun.testnexus.io;

import com.fasterxml.jackson.databind.JsonNode;
import org.sun.testnexus.io.json.JsonUtils;

import java.util.ArrayList;
import java.util.List;

public abstract class IoUtils {

    public static List<JsonNode> readAsJsonNodeList(final String fileName) {
        JsonNode jsonNode = getJsonNode(fileName);
        if (jsonNode.isArray()) {
            return toJsonNodes(jsonNode);
        }
        return List.of(jsonNode);
    }

    public static <V> List<V> readValues(final String fileName, final Class<V> aClass) {
        return readAsJsonNodeList(fileName)
                .stream()
                .map(jsonNode -> JsonUtils.readValue(jsonNode, aClass))
                .toList();
    }

    public static List<String> readAsStringList(final String fileName) {
        return readAsJsonNodeList(fileName)
                .stream()
                .map(JsonNode::asText)
                .toList();
    }

    private static List<JsonNode> toJsonNodes(final JsonNode jsonNode) {
        List<JsonNode> jsonObjects = new ArrayList<>();
        jsonNode.forEach(jsonObjects::add);
        return List.copyOf(jsonObjects);
    }

    public static JsonNode getJsonNode(final String fileName) {
        JsonNode jsonNode = JsonUtils.readTree(ResourceUtil.getResourceAsStream(fileName));
        if (jsonNode == null || jsonNode.isMissingNode()) {
            throw new IllegalArgumentException("Resource contains no JSON content: " + fileName);
        }
        return jsonNode;
    }
}
