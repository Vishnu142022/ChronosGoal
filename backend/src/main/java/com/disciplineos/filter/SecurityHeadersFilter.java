package com.disciplineos.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Adds baseline response security headers to API responses.
 */
public class SecurityHeadersFilter implements Filter {

    /** Creates the API security-header filter. */
    public SecurityHeadersFilter() {
    }

    /**
     * Sets security headers before continuing through the API chain.
     *
     * @param request incoming servlet request
     * @param response outgoing servlet response
     * @param chain remaining filters and servlet
     * @throws IOException when downstream response writing fails
     * @throws ServletException when downstream processing fails
     */
    @Override
    public void doFilter(
            ServletRequest request,
            ServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        httpResponse.setHeader("X-Content-Type-Options", "nosniff");
        httpResponse.setHeader("X-Frame-Options", "DENY");
        httpResponse.setHeader("Referrer-Policy", "same-origin");
        httpResponse.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
