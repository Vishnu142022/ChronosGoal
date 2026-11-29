package com.disciplineos.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Verifies baseline security headers on API responses. */
class SecurityHeadersFilterTest {

    @Test
    void addsRequiredHeadersAndContinues() throws Exception {
        SecurityHeadersFilter filter = new SecurityHeadersFilter();
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(null, response, chain);

        verify(response).setHeader("X-Content-Type-Options", "nosniff");
        verify(response).setHeader("X-Frame-Options", "DENY");
        verify(response).setHeader("Referrer-Policy", "same-origin");
        verify(response).setHeader("Cache-Control", "no-store");
        verify(chain).doFilter(null, response);
    }
}
