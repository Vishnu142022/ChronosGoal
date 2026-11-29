package com.disciplineos.security;

import jakarta.servlet.http.HttpSession;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Creates and stores cryptographically random CSRF tokens in HTTP sessions.
 */
public final class SessionCsrfToken {

    /** HTTP session attribute containing the active CSRF token. */
    public static final String SESSION_ATTRIBUTE = "csrfToken";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private SessionCsrfToken() {
    }

    /**
     * Replaces the session token with a new 32-byte URL-safe random value.
     *
     * @param session session that will own the token
     * @return the newly stored token
     */
    public static String rotate(HttpSession session) {
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        session.setAttribute(SESSION_ATTRIBUTE, token);
        return token;
    }

    /**
     * Returns the session token, creating one if this session predates CSRF support.
     *
     * @param session session that owns the token
     * @return the active token
     */
    public static String getOrCreate(HttpSession session) {
        Object value = session.getAttribute(SESSION_ATTRIBUTE);
        return value instanceof String token && !token.isEmpty() ? token : rotate(session);
    }
}
