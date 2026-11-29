package com.disciplineos.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.util.function.Function;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers CSRF token and origin enforcement without a database. */
class CsrfFilterTest {

    private static final String VALID_ORIGIN = "http://localhost:3000";

    @Test
    void rejectsMutationWithoutToken() throws Exception {
        HttpServletRequest request = request("POST", "/api/goals", VALID_ORIGIN);
        HttpServletResponse response = response();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        assertRejected(response);
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void rejectsMutationWithWrongToken() throws Exception {
        HttpServletRequest request = request("POST", "/api/goals", VALID_ORIGIN);
        HttpServletResponse response = response();
        HttpSession session = sessionWithToken("expected");
        when(request.getSession(false)).thenReturn(session);
        when(request.getHeader("X-CSRF-Token")).thenReturn("wrong");

        filter().doFilter(request, response, mock(FilterChain.class));

        assertRejected(response);
    }

    @Test
    void passesMutationWithMatchingTokenAndAllowedOrigin() throws Exception {
        HttpServletRequest request = request("PATCH", "/api/goals/1", VALID_ORIGIN);
        HttpServletResponse response = response();
        HttpSession session = sessionWithToken("matching-token");
        FilterChain chain = mock(FilterChain.class);
        when(request.getSession(false)).thenReturn(session);
        when(request.getHeader("X-CSRF-Token")).thenReturn("matching-token");

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void getDoesNotRequireTokenOrOrigin() throws Exception {
        HttpServletRequest request = request("GET", "/api/goals", null);
        HttpServletResponse response = response();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void rejectsBadOriginEvenWhenTokenMatches() throws Exception {
        HttpServletRequest request = request("DELETE", "/api/goals/1", "https://evil.example");
        HttpServletResponse response = response();
        HttpSession session = sessionWithToken("matching-token");
        when(request.getSession(false)).thenReturn(session);
        when(request.getHeader("X-CSRF-Token")).thenReturn("matching-token");

        filter().doFilter(request, response, mock(FilterChain.class));

        assertRejected(response);
    }

    @Test
    void permitsLoginWithoutTokenFromAllowedOrigin() throws Exception {
        HttpServletRequest request = request("POST", "/api/login", VALID_ORIGIN);
        HttpServletResponse response = response();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    private CsrfFilter filter() {
        Function<String, String> environment = name ->
                "ALLOWED_ORIGINS".equals(name) ? VALID_ORIGIN : null;
        return new CsrfFilter(environment);
    }

    private HttpServletRequest request(String method, String uri, String origin) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getRequestURI()).thenReturn(uri);
        when(request.getContextPath()).thenReturn("");
        when(request.getHeader("Origin")).thenReturn(origin);
        return request;
    }

    private HttpSession sessionWithToken(String token) {
        HttpSession session = mock(HttpSession.class);
        when(session.getAttribute("csrfToken")).thenReturn(token);
        return session;
    }

    private HttpServletResponse response() throws Exception {
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(response.getWriter()).thenReturn(mock(PrintWriter.class));
        return response;
    }

    private void assertRejected(HttpServletResponse response) throws Exception {
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
        verify(response.getWriter()).write(
                "{\"success\":false,\"message\":\"CSRF validation failed\"}");
    }
}
