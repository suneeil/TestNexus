package org.sun.testnexus.rest;

import lombok.Getter;

public class RequestConfig {

    @Getter
    private boolean relaxedHTTPSValidation =false;
    @Getter
    private boolean urlEncodingEnabled = true;
    @Getter
    private Boolean followRedirects;
    @Getter
    private String proxyHost = null;
    @Getter
    private Integer proxyPort = null;


    private RequestConfig() {
    }

    public static RequestConfig defaults() {
        return new RequestConfig();
    }

    public RequestConfig withRelaxedHTTPS() {
        this.relaxedHTTPSValidation = true;
        return this;
    }

    public RequestConfig withUrlEncodingEnabled(boolean enabled) {
        this.urlEncodingEnabled = enabled;
        return this;
    }

    /**
     * Controls whether this request follows HTTP redirects. Use false to receive the original response.
     */
    public RequestConfig withFollowRedirects(boolean followRedirects) {
        this.followRedirects = followRedirects;
        return this;
    }

    public RequestConfig withProxy(String host, int port) {
        this.proxyHost = host;
        this.proxyPort = port;
        return this;
    }

    public boolean hasProxy() {
        return proxyHost != null && proxyPort != null;
    }

}
