package org.sun.testnexus.auth;

import java.time.Clock;
import java.util.Objects;

/** An access token with a known absolute expiry in epoch milliseconds. */
public record AccessToken(String token, long expiresAtEpochMillis) {
    public AccessToken {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Access token must be nonblank");
        }
        if (expiresAtEpochMillis <= 0) {
            throw new IllegalArgumentException("Access token expiry must be a positive epoch timestamp");
        }
    }

    public boolean isExpired(long bufferMs) {
        return isExpired(bufferMs, Clock.systemUTC());
    }

    public boolean isExpired(long bufferMs, Clock clock) {
        validateBuffer(bufferMs);
        return Objects.requireNonNull(clock, "clock").millis() >= expiresAtEpochMillis - bufferMs;
    }

    static void validateBuffer(long bufferMs) {
        if (bufferMs < 0) {
            throw new IllegalArgumentException("Expiry buffer must be non-negative");
        }
    }

    @Override
    public String toString() {
        return "AccessToken[token=<redacted>, expiresAtEpochMillis=" + expiresAtEpochMillis + "]";
    }
}
