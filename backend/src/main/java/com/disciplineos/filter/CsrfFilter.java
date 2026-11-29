package com.disciplineos.filter;

import com.disciplineos.security.SessionCsrfToken;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Validates request origins and session-bound CSRF tokens for mutating API calls.
 */
public class CsrfFilter implements Filter {

    private static final String DEFAULT_ALLOWED_ORIGINS =
            "http://localhost:3000,http://127.0.0.1:3000";
    private static final Set<String> MUTATING_METHODS =
            Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> TOKEN_EXEMPT_PATHS =
            Set.of("/api/login", "/api/register", "/api/admin-login");

    private final Set<String> allowedOrigins;

    /** Creates the production filter using the ALLOWED_ORIGINS environment variable. */
    public CsrfFilter() {
        this(System::getenv);
    }

    CsrfFilter(Function<String, String> environmentLookup) {
        String configuredOrigins = environmentLookup.apply("ALLOWED_ORIGINS");
        if (configuredOrigins == null || configuredOrigins.isBlank()) {
            configuredOrigins = DEFAULT_ALLOWED_ORIGINS;
        }
        allowedOrigins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .map(CsrfFilter::normalizeOrigin)
                .filter(origin -> origin != null)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Enforces the configured origin allow-list and session CSRF token on mutations.
     *
     * @param request incoming servlet request
     * @param response outgoing servlet response
     * @param chain remaining filters and servlet
     * @throws IOException when writing a rejection response fails
     * @throws ServletException when downstream processing fails
     */
    @Override
    public void doFilter(
            ServletRequest request,
            ServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        String method = httpRequest.getMethod();
        if (!MUTATING_METHODS.contains(method == null ? "" : method.toUpperCase(Locale.ROOT))) {
            chain.doFilter(request, response);
            return;
        }

        if (!hasAllowedOrigin(httpRequest)) {
            reject(httpResponse);
            return;
        }

        String path = httpRequest.getRequestURI()
                .substring(httpRequest.getContextPath().length());
        if (!TOKEN_EXEMPT_PATHS.contains(path)) {
            HttpSession session = httpRequest.getSession(false);
            Object storedToken = session == null
                    ? null
                    : session.getAttribute(SessionCsrfToken.SESSION_ATTRIBUTE);
            String suppliedToken = httpRequest.getHeader("X-CSRF-Token");
            if (!(storedToken instanceof String expectedToken)
                    || suppliedToken == null
                    || !MessageDigest.isEqual(
                            expectedToken.getBytes(StandardCharsets.UTF_8),
                            suppliedToken.getBytes(StandardCharsets.UTF_8))) {
                reject(httpResponse);
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private boolean hasAllowedOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null || origin.isBlank()) {
            origin = request.getHeader("Referer");
        }
        String normalized = normalizeOrigin(origin);
        return normalized != null && allowedOrigins.contains(normalized);
    }

    private static String normalizeOrigin(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(value.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || uri.getRawUserInfo() != null
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return null;
            }
            int port = uri.getPort();
            String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            boolean defaultPort = port == -1
                    || ("http".equals(normalizedScheme) && port == 80)
                    || ("https".equals(normalizedScheme) && port == 443);
            return normalizedScheme + "://" + normalizedHost
                    + (defaultPort ? "" : ":" + port);
        } catch (URISyntaxException exception) {
            return null;
        }
    }

    private static void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"success\":false,\"message\":\"CSRF validation failed\"}");
    }
}
