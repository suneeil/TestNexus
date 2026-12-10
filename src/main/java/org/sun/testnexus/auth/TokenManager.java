package org.sun.testnexus.auth;

import java.time.Clock;
import java.util.Objects;

/** An instance-scoped token cache for one provider and credential context. */
public final class TokenManager {
    private static final long DEFAULT_EXPIRY_BUFFER_MS = 30_000;

    private final AccessTokenProvider provider;
    private final long expiryBufferMs;
    private final Clock clock;
    private AccessToken cachedToken;

    public TokenManager(AccessTokenProvider provider) {
        this(provider, DEFAULT_EXPIRY_BUFFER_MS);
    }

    public TokenManager(AccessTokenProvider provider, long expiryBufferMs) {
        this(provider, expiryBufferMs, Clock.systemUTC());
    }

    public TokenManager(AccessTokenProvider provider, long expiryBufferMs, Clock clock) {
        this.provider = Objects.requireNonNull(provider, "provider");
        AccessToken.validateBuffer(expiryBufferMs);
        this.expiryBufferMs = expiryBufferMs;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Returns a reusable token or refreshes it on demand. Calls on this manager wait for an
     * in-progress fetch. A valid token already within the buffer is returned for this call only.
     */
    public synchronized String getToken() {
        if (cachedToken != null && !cachedToken.isExpired(expiryBufferMs, clock)) {
            return cachedToken.token();
        }

        cachedToken = null;
        AccessToken fetchedToken = fetchToken();
        long now = clock.millis();
        if (now >= fetchedToken.expiresAtEpochMillis()) {
            throw new IllegalStateException("Access token provider returned an expired token");
        }
        if (now < fetchedToken.expiresAtEpochMillis() - expiryBufferMs) {
            cachedToken = fetchedToken;
        }
        return fetchedToken.token();
    }

    /** Clears the cached token after any in-progress fetch. Previously returned tokens remain valid until revoked or expired. */
    public synchronized void invalidate() {
        cachedToken = null;
    }

    private AccessToken fetchToken() {
        AccessToken token;
        try {
            token = provider.fetchToken();
        } catch (RuntimeException failure) {
            // Provider exceptions can contain credentials, response bodies, or access tokens.
            throw new IllegalStateException("Access token fetch failed; check the provider configuration and token endpoint");
        }
        if (token == null) {
            throw new IllegalStateException("Access token provider returned no token");
        }
        return token;
    }
}
