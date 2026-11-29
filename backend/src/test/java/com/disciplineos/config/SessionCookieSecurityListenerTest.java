package com.disciplineos.config;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.SessionCookieConfig;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers the configured session-cookie Secure flag. */
class SessionCookieSecurityListenerTest {

    @Test
    void secureFlagDefaultsToTrue() {
        assertSecureFlag(null, true);
    }

    @Test
    void falseEnvironmentValueEnablesPlainHttpDevelopment() {
        assertSecureFlag("false", false);
    }

    private void assertSecureFlag(String configured, boolean expected) {
        ServletContext context = mock(ServletContext.class);
        SessionCookieConfig cookieConfig = mock(SessionCookieConfig.class);
        when(context.getSessionCookieConfig()).thenReturn(cookieConfig);
        SessionCookieSecurityListener listener =
                new SessionCookieSecurityListener(name ->
                        "COOKIE_SECURE".equals(name) ? configured : null);

        listener.contextInitialized(new ServletContextEvent(context));

        verify(cookieConfig).setSecure(expected);
    }
}
