package com.disciplineos.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.SessionCookieConfig;

import java.util.function.Function;

/**
 * Applies the deployment-configured Secure flag to the session cookie.
 */
public class SessionCookieSecurityListener implements ServletContextListener {

    private final Function<String, String> environmentLookup;

    /** Creates the listener using the process environment. */
    public SessionCookieSecurityListener() {
        this(System::getenv);
    }

    SessionCookieSecurityListener(Function<String, String> environmentLookup) {
        this.environmentLookup = environmentLookup;
    }

    /**
     * Configures secure session cookies, defaulting to Secure unless explicitly disabled.
     *
     * @param event servlet context initialization event
     */
    @Override
    public void contextInitialized(ServletContextEvent event) {
        String configuredValue = environmentLookup.apply("COOKIE_SECURE");
        boolean secure = !"false".equalsIgnoreCase(
                configuredValue == null ? "" : configuredValue.trim());
        SessionCookieConfig cookieConfig =
                event.getServletContext().getSessionCookieConfig();
        cookieConfig.setSecure(secure);
    }
}
