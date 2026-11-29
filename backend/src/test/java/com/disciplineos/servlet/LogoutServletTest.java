package com.disciplineos.servlet;

import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests logout's session invalidation behavior. */
class LogoutServletTest {

    @Test
    void invalidatesTheCurrentSession() throws Exception {
        LogoutServlet servlet = new LogoutServlet();
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);
        ServletContext context = mock(ServletContext.class);
        SessionCookieConfig cookieConfig = mock(SessionCookieConfig.class);
        StringWriter body = new StringWriter();
        when(request.getSession(false)).thenReturn(session);
        when(request.getServletContext()).thenReturn(context);
        when(request.getContextPath()).thenReturn("/discipline-os-backend");
        when(context.getSessionCookieConfig()).thenReturn(cookieConfig);
        when(cookieConfig.getPath()).thenReturn("/discipline-os-backend");
        when(cookieConfig.isSecure()).thenReturn(true);
        when(response.getWriter()).thenReturn(new PrintWriter(body));

        servlet.doPost(request, response);

        verify(session).invalidate();
        verify(response).addCookie(org.mockito.ArgumentMatchers.argThat(cookie ->
                "JSESSIONID".equals(cookie.getName())
                        && "".equals(cookie.getValue())
                        && cookie.getMaxAge() == 0
                        && cookie.isHttpOnly()
                        && cookie.getSecure()
                        && "/discipline-os-backend".equals(cookie.getPath())));
        verify(response).setStatus(HttpServletResponse.SC_OK);
        assertTrue(body.toString().contains("\"success\":true"));
    }

    @Test
    void logsOutWithoutAnExistingSession() throws Exception {
        LogoutServlet servlet = new LogoutServlet();
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        ServletContext context = mock(ServletContext.class);
        SessionCookieConfig cookieConfig = mock(SessionCookieConfig.class);
        when(request.getSession(false)).thenReturn(null);
        when(request.getServletContext()).thenReturn(context);
        when(request.getContextPath()).thenReturn("");
        when(context.getSessionCookieConfig()).thenReturn(cookieConfig);
        when(cookieConfig.getPath()).thenReturn(null);
        when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));

        servlet.doPost(request, response);

        verify(response).addCookie(org.mockito.ArgumentMatchers.argThat(
                cookie -> "JSESSIONID".equals(cookie.getName()) && cookie.getMaxAge() == 0));
    }
}

