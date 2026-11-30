package org.sun.testnexus.io.json;

import org.json.JSONException;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;

public class JsonCompareUtil {

    public static void assertJsonEquals(String expectedJson, String actualJson) throws JSONException {
        JSONAssert.assertEquals(expectedJson, actualJson, JSONCompareMode.STRICT);
    }

    public static void assertJsonLenientEquals(String expectedJson, String actualJson) throws JSONException {
        JSONAssert.assertEquals(expectedJson, actualJson, JSONCompareMode.LENIENT);
    }

    public static void assertJsonNonExtensible(String expectedJson, String actualJson) throws JSONException {
        JSONAssert.assertEquals(expectedJson, actualJson, JSONCompareMode.NON_EXTENSIBLE);
    }

    public static void assertJsonStrictOrder(String expectedJson, String actualJson) throws JSONException {
        JSONAssert.assertEquals(expectedJson, actualJson, JSONCompareMode.STRICT_ORDER);
    }
}
