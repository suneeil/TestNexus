package org.sun.testnexus.rest;

import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import lombok.extern.slf4j.Slf4j;
import org.sun.testnexus.common.ResponseTimeLogger;
import org.sun.testnexus.report.AllureRestFilter;
import org.sun.testnexus.report.ReportContextRegistry;


import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import static org.sun.testnexus.common.PropertyFileUtil.getProperty;

@Slf4j
public class RestUtils {
    private static final ConcurrentMap<String, String> requestDetailsMap = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, String> responseDetailsMap = new ConcurrentHashMap<>();

    private static final String GET_METHOD = "GET";
    private static final String PUT_METHOD = "PUT";
    private static final String POST_METHOD = "POST";
    private static final String DELETE_METHOD = "DELETE";
    private static final String PATCH_METHOD = "PATCH";

    private static final ThreadLocal<Map<String, String>> HOSTS = new ThreadLocal<>();

    public static void setHosts(Map<String, String> hosts) {
        ReportContextRegistry.currentHosts().ifPresent(contextHosts -> {
            contextHosts.clear();
            contextHosts.putAll(hosts);
        });
        HOSTS.set(new HashMap<>(hosts));
    }

    public static String getHost(String key) {
        Map<String, String> contextHosts = ReportContextRegistry.currentHosts().orElse(null);
        if(contextHosts != null && contextHosts.containsKey(key)) {
            return contextHosts.get(key);
        }
        Map<String, String> hosts = HOSTS.get();
        if(hosts == null) {
            throw new IllegalStateException("Hosts not found for key: " + key);
        }
        return hosts.get(key);
    }

    public static Map<String, String> getHosts() {
        Map<String, String> contextHosts = ReportContextRegistry.currentHosts().orElse(null);
        if(contextHosts != null && !contextHosts.isEmpty()) {
            return Collections.unmodifiableMap(new HashMap<>(contextHosts));
        }
        Map<String, String> hosts = HOSTS.get();
        if(hosts == null) {
            throw new IllegalStateException("Hosts not configured for current thread. Call setHosts() first.");
        }
        return Collections.unmodifiableMap(hosts);
    }


    public static void addHosts(String key, String url) {
        Map<String, String> contextHosts = ReportContextRegistry.currentHosts().orElse(null);
        if(contextHosts != null) {
            contextHosts.put(key, url);
        }
        Map<String, String> hosts = HOSTS.get();
        if(hosts == null && contextHosts == null) {
            throw new IllegalStateException("Hosts not configured for current thread. Call setHosts() first.");
        }
        if(hosts != null) {
            hosts.put(key, url);
        }
    }

    private static RestAssuredConfig getRestAssuredConfig() {
        return RestAssured.config()
                .httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("CONNECTION_TIMEOUT",
                                Integer
                                        .parseInt(getProperty("connection.timeout", "600000")))
                        .setParam("SO_TIMEOUT", Integer.parseInt(
                                getProperty("connection.timeout", "600000")
                        ))
                );
    }

    private static RequestSpecification getRequestSpec(String hostKey) {
        return RestAssured
                .given()
                .filter(new AllureRestFilter())
                .config(getRestAssuredConfig())
                .baseUri(getHost(hostKey));
    }

    private static RequestSpecification getRequestSpec(String hostKey, Object requestPayload, Map<String, String> headers) {
        return getRequestSpec(hostKey)
                .headers(headers)
                .body(requestPayload);
    }

    private static RequestSpecification getRequestSpec(String hostKey, RequestConfig requestConfig) {
        RequestSpecification requestSpecification = getRequestSpec(hostKey)
                .config(getRestAssuredConfig())
                .baseUri(getHost(hostKey));
        return applyConfig(requestSpecification, requestConfig);

    }

    private static RequestSpecification getRequestSpec(String hostKey, Object reqPayload, Map<String, String> headers, RequestConfig config) {
        RequestSpecification spec = getRequestSpec(hostKey)
                .headers(headers)
                .body(reqPayload);
        return applyConfig(spec, config);
    }


    private static RequestSpecification applyConfig(RequestSpecification spec, RequestConfig config) {
        if(config == null) {
            return spec;
        }

        if(config.isRelaxedHTTPSValidation()) {
            spec = spec.relaxedHTTPSValidation();
        }

        if(!config.isUrlEncodingEnabled()) {
            spec = spec.urlEncodingEnabled(false);
        }

        if(config.hasProxy()) {
            spec = spec.proxy(config.getProxyHost(), config.getProxyPort());
        }

        Boolean followRedirects = config.getFollowRedirects();
        if (followRedirects != null) {
            spec = spec.redirects().follow(followRedirects);
        }

        return spec;
    }

    public static String getRequestDetails(String testId) {
        return requestDetailsMap.get(testId);
    }

    public static String getResponseDetails(String testId) {
        return responseDetailsMap.get(testId);
    }

    public static void removeRequestDetails(String testId) {
        requestDetailsMap.remove(testId);
    }

    public static void removeResponseDetails(String testId) {
        responseDetailsMap.remove(testId);
    }

    private static void logResponseTime(String method, String url, Response response) {
        long responseTime = response.getTime();
        //Log to Allure or ExtentManager
        //TO::DO

        //Log to REST file (NEW)
        ResponseTimeLogger.logRest(method, url, responseTime);
    }

    private static RequestSpecification addParamsToRequest(RequestSpecification requestSpec, Map<String, ?> pathParams,
                                                           Map<String, ?> queryParams) {
        if(pathParams != null && !pathParams.isEmpty()) {
            requestSpec = requestSpec.pathParams(pathParams);
        }
        if(queryParams != null && !queryParams.isEmpty()) {
            requestSpec = requestSpec.queryParams(queryParams);
        }
        return requestSpec;
    }

    private static String buildFullUrl(String url, Map<String, ?> pathParams, Map<String, ?> queryParams) {
        if(pathParams != null && !pathParams.isEmpty()) {
            url = replacePathParamsWithValues(url, pathParams);
        }
        if(queryParams != null && !queryParams.isEmpty()) {
            url = appendQueryParameters(url, queryParams);
        }
        return url;
    }

    private static String replacePathParamsWithValues(String url, Map<String,?> pathParams) {
        StringBuilder urlBuilder = new StringBuilder(url);
        for(Map.Entry<String, ?> entry : pathParams.entrySet()) {
            String key = "{" + entry.getKey() + "}";
            int start;
            while((start = urlBuilder.indexOf(key)) != -1) {
                urlBuilder.replace(start, start + key.length(), entry.getValue().toString());
            }
        }
        return urlBuilder.toString();
    }

    private static String appendQueryParameters(String url, Map<String,?> queryParams) {
        if(queryParams.isEmpty()) {
            return url;
        }
        StringBuilder urlBuilder = new StringBuilder(url);
        urlBuilder.append('?');

        queryParams.entrySet().stream()
                .map(
                        entry -> entry.getKey() + "=" + URLEncoder
                                .encode(
                                        entry.getValue().toString(), StandardCharsets.UTF_8
                                )
                )
                .forEach(param -> urlBuilder.append(param).append('&'));

        urlBuilder.setLength(urlBuilder.length() - 1);
        return urlBuilder.toString();
    }

    public static Response get(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey).headers(headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.get(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(GET_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in GET request: " + e.getMessage());
            throw new RuntimeException("Failed to perform GET request", e);
        }
    }

    public static Response get(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, config).headers(headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.get(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(GET_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in GET request: " + e.getMessage());
            throw new RuntimeException("Failed to perform GET request", e);
        }
    }

    public static Response post(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, payload, headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.post(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(POST_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in POST request: " + e.getMessage());
            throw new RuntimeException("Failed to perform POST request", e);
        }
    }

    public static Response post(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, payload, headers, config);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.post(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(POST_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in POST request: " + e.getMessage());
            throw new RuntimeException("Failed to perform POST request", e);
        }
    }

    public static Response put(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, payload, headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.put(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(PUT_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in PUT request: " + e.getMessage());

            throw new RuntimeException("Failed to perform PUT request", e);
        }
    }

    public static Response put(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, payload, headers, config);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.put(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(PUT_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in PUT request: " + e.getMessage());
            throw new RuntimeException("Failed to perform PUT request", e);
        }
    }

    public static Response delete(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey).headers(headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.delete(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(DELETE_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in DELETE request: " + e.getMessage());

            throw new RuntimeException("Failed to perform DELETE request", e);
        }
    }

    public static Response delete(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, config).headers(headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.delete(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(DELETE_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in DELETE request: " + e.getMessage());
            throw new RuntimeException("Failed to perform DELETE request", e);
        }
    }

    public static Response patch(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, payload, headers);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.patch(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(PATCH_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in PATCH request: " + e.getMessage());
            throw new RuntimeException("Failed to perform PATCH request", e);
        }
    }

    public static Response patch(
            String hostKey,
            String path,
            Object payload,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec = getRequestSpec(hostKey, payload, headers, config);

            requestSpec =
                    addParamsToRequest(requestSpec, pathParams, queryParams);

            Response response = requestSpec.patch(path);


            String fullUrl = buildFullUrl(
                    getHost(hostKey) + path,
                    pathParams,
                    queryParams
            );

            logResponseTime(PATCH_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in PATCH request: " + e.getMessage());
            throw new RuntimeException("Failed to perform PATCH request", e);
        }
    }


    /**
     * Performs a POST request to upload a file with query parameters.
     */
    public static Response postFileWithQueryParams(
            String hostKey,
            String path,
            File file,
            Map<String, String> headers,
            ContentType fileContentType,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            String url = getHost(hostKey) + path;

            RequestSpecification requestSpec = getRequestSpec(hostKey)
                    .headers(headers)
                    .multiPart("file", file, fileContentType.toString())
                    .contentType(ContentType.MULTIPART)
                    .queryParams(queryParams);

            Response response = requestSpec.post(url);


            String fullUrl = appendQueryParameters(url, queryParams);
            logResponseTime(POST_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
        //    getReportManager().logInfoDetails("Error in postFileWithQueryParams request: " + e.getMessage());
            throw new RuntimeException(
                    "Failed to perform postFileWithQueryParams request", e
            );
        }
    }

    /**
     * Performs a POST request to upload a file with additional multipart
     * configuration.
     */
    public static Response postFileWithAdditionalConfig(
            String hostKey,
            String path,
            File file,
            Map<String, String> headers,
            String additionalMultipartConfigKey,
            String additionalMultipartConfigVal,
            String additionalContentType,
            Map<String, String> queryParam) {

        headers = headers != null ? headers : new HashMap<>();
        queryParam = queryParam != null ? queryParam : new HashMap<>();

        try {
            String url = getHost(hostKey) + path;

            RequestSpecification requestSpec = getRequestSpec(hostKey)
                    .headers(headers)
                    .multiPart("file", file)
                    .multiPart(
                            additionalMultipartConfigKey,
                            additionalMultipartConfigVal,
                            additionalContentType
                    )
                    .contentType(ContentType.MULTIPART)
                    .queryParams(queryParam);

            Response response = requestSpec.post(url);


            String fullUrl = appendQueryParameters(url, queryParam);
            logResponseTime(POST_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails(+ e.getMessage());
            throw new RuntimeException(
                    "Failed to perform postFileWithAdditionalConfig request", e
            );
        }
    }

    public static Response postAsForm(
            String hostKey,
            String path,
            Map<String, String> formParameters,
            Map<String, String> headers) {

        formParameters = formParameters != null
                ? formParameters
                : new HashMap<>();

        headers = headers != null ? headers : new HashMap<>();

        try {
            String url = getHost(hostKey) + path;

            RequestSpecification requestSpec = RestAssured.given()
                    .filter(new AllureRestFilter())
                    .config(getRestAssuredConfig())
                    .headers(headers)
                    .formParams(formParameters)
                    .contentType(ContentType.URLENC);

            Response response = requestSpec
                    .when()
                    .post(url);

            logResponseTime(POST_METHOD, url, response);

            return response;
        } catch (Exception e) {
        //    getReportManager().logInfoDetails("Error in postAsForm request: " + e.getMessage());
            throw new RuntimeException(
                    "Failed to perform postAsForm request", e
            );
        }
    }

    /**
     * Performs a POST request to upload a file with additional multipart
     * configuration.
     */
    public static Response postFile(
            String hostKey,
            String path,
            File file,
            Map<String, String> headers,
            String additionalMultipartConfigKey,
            String additionalMultipartConfigVal,
            String additionalContentType,
            Map<String, String> queryParam) {

        headers = headers != null ? headers : new HashMap<>();
        queryParam = queryParam != null ? queryParam : new HashMap<>();

        try {
            String url = getHost(hostKey) + path;

            RequestSpecification requestSpec = getRequestSpec(hostKey)
                    .headers(headers)
                    .multiPart("file", file)
                    .multiPart(
                            additionalMultipartConfigKey,
                            additionalMultipartConfigVal,
                            additionalContentType
                    )
                    .contentType(ContentType.MULTIPART)
                    .queryParams(queryParam);

            Response response = requestSpec.post(url);


            String fullUrl = appendQueryParameters(url, queryParam);
            logResponseTime(POST_METHOD, fullUrl, response);

            return response;
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in postFile request: " + e.getMessage());

            throw new RuntimeException(
                    "Failed to perform postFile request", e
            );
        }
    }

    public static byte[] getAsByteArray(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey).headers(headers);

            requestSpec = addParamsToRequest(
                    requestSpec,
                    pathParams,
                    queryParams
            );

            String url = getHost(hostKey) + path;
            Response response = requestSpec.get(url);


            String fullUrl = buildFullUrl(url, pathParams, queryParams);
            logResponseTime(GET_METHOD, fullUrl, response);

            return response.asByteArray();
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in getAsByteArray request: " + e.getMessage());

            throw new RuntimeException(
                    "Failed to perform getAsByteArray request", e
            );
        }
    }

    /**
     * Performs a GET request and returns the response as a byte array using
     * custom configuration.
     */
    public static byte[] getAsByteArray(
            String hostKey,
            String path,
            Map<String, String> headers,
            Map<String, ?> pathParams,
            Map<String, ?> queryParams,
            RequestConfig config) {

        headers = headers != null ? headers : new HashMap<>();
        pathParams = pathParams != null ? pathParams : new HashMap<>();
        queryParams = queryParams != null ? queryParams : new HashMap<>();

        try {
            RequestSpecification requestSpec =
                    getRequestSpec(hostKey, config).headers(headers);

            requestSpec = addParamsToRequest(
                    requestSpec,
                    pathParams,
                    queryParams
            );

            String url = getHost(hostKey) + path;
            Response response = requestSpec.get(url);


            String fullUrl = buildFullUrl(url, pathParams, queryParams);
            logResponseTime(GET_METHOD, fullUrl, response);

            return response.asByteArray();
        } catch (Exception e) {
            //getReportManager().logInfoDetails("Error in getAsByteArray request: " + e.getMessage());

            throw new RuntimeException(
                    "Failed to perform getAsByteArray request", e
            );
        }
    }


}
