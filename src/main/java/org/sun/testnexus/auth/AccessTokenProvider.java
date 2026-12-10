package org.sun.testnexus.auth;

/**
 * Fetches an access token with a known expiry for a configured identity.
 * Providers should use bounded network timeouts and keep credentials and tokens out of logs
 * and reports. A provider shared by multiple managers must support concurrent invocations.
 * A provider must not call its own manager to retrieve the token being fetched.
 */
@FunctionalInterface
public interface AccessTokenProvider {
    AccessToken fetchToken();
}
