package ch.eneas.flips.mcp.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.Set;

record Authenticator(String token, Set<String> allowedOrigins) {
    private static final String PREFIX = "Bearer ";

    Authenticator {
        if (token.isBlank()) {
            throw new IllegalArgumentException("The token must not be blank");
        }
        allowedOrigins = Set.copyOf(allowedOrigins);
    }

    boolean isAuthorized(Optional<String> authorization) {
        if (authorization.isEmpty() || !authorization.get().regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            return false;
        }
        byte[] given = authorization.get().substring(PREFIX.length()).strip().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(given, token.getBytes(StandardCharsets.UTF_8));
    }

    boolean isOriginAllowed(Optional<String> origin) {
        return origin.isEmpty() || allowedOrigins.contains(origin.get());
    }
}
