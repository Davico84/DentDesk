package com.odontorisas.infra.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Construye las cookies de refresco: {@code HttpOnly} + {@code Secure} + {@code SameSite=Lax}. El valor nunca es
 * accesible por JavaScript. Hay dos, una por tipo de sesión, con nombre y path propios para que el navegador mande
 * a cada endpoint solo la suya (add-platform-console design.md D3):
 * <ul>
 *   <li>clínica: {@code refresh_token}, acotada a la base de la API + {@code /auth} ({@code /api/auth});</li>
 *   <li>plataforma: {@code platform_refresh_token}, acotada a la base + {@code /platform/auth}
 *       ({@code /api/platform/auth}).</li>
 * </ul>
 *
 * <p>El path incluye el {@code server.servlet.context-path} (add-cloud-deployment D1): el navegador
 * compara el path de la cookie con la URL real, y una cookie {@code Path=/auth} no viajaría a
 * {@code /api/auth/refresh}. La cookie de alta y la de borrado salen del mismo builder.
 */
@Component
public class RefreshCookieFactory {

    static final String DEFAULT_PLATFORM_COOKIE_NAME = "platform_refresh_token";

    private final SecurityProperties props;
    private final String cookiePath;
    private final String platformCookieName;
    private final String platformCookiePath;

    @Autowired
    public RefreshCookieFactory(SecurityProperties props,
                                @Value("${server.servlet.context-path:}") String contextPath,
                                @Value("${app.security.cookie.platform-refresh-name:" + DEFAULT_PLATFORM_COOKIE_NAME
                                    + "}") String platformCookieName) {
        this.props = props;
        this.cookiePath = cookiePath(contextPath);
        this.platformCookieName = platformCookieName;
        this.platformCookiePath = normalizedBase(contextPath) + "/platform/auth";
    }

    RefreshCookieFactory(SecurityProperties props, String contextPath) {
        this(props, contextPath, DEFAULT_PLATFORM_COOKIE_NAME);
    }

    /** Base de la API normalizada + {@code /auth}: vacía → {@code /auth}; {@code /api} o {@code /api/} → {@code /api/auth}. */
    static String cookiePath(String contextPath) {
        return normalizedBase(contextPath) + "/auth";
    }

    private static String normalizedBase(String contextPath) {
        String base = contextPath == null ? "" : contextPath.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (!base.isEmpty() && !base.startsWith("/")) {
            base = "/" + base;
        }
        return base;
    }

    public String cookieName() {
        return props.cookie().refreshName();
    }

    public String platformCookieName() {
        return platformCookieName;
    }

    /** Cookie de clínica con el refresh token y su vida útil hasta {@code expiresAt}. */
    public ResponseCookie create(String value, Instant expiresAt) {
        return withMaxAge(baseBuilder(cookieName(), value, cookiePath), expiresAt);
    }

    /** Cookie de borrado (maxAge=0) para el logout de clínica. */
    public ResponseCookie clear() {
        return baseBuilder(cookieName(), "", cookiePath).maxAge(0).build();
    }

    /** Cookie de plataforma hasta {@code expiresAt}: el vencimiento absoluto de la sesión (design.md D2). */
    public ResponseCookie createPlatform(String value, Instant expiresAt) {
        return withMaxAge(baseBuilder(platformCookieName, value, platformCookiePath), expiresAt);
    }

    /** Cookie de borrado de la sesión de plataforma; no toca la de clínica. */
    public ResponseCookie clearPlatform() {
        return baseBuilder(platformCookieName, "", platformCookiePath).maxAge(0).build();
    }

    private static ResponseCookie withMaxAge(ResponseCookie.ResponseCookieBuilder builder, Instant expiresAt) {
        long maxAgeSeconds = Math.max(0, Duration.between(Instant.now(), expiresAt).getSeconds());
        return builder.maxAge(maxAgeSeconds).build();
    }

    private ResponseCookie.ResponseCookieBuilder baseBuilder(String name, String value, String path) {
        return ResponseCookie.from(name, value)
            .httpOnly(true)
            .secure(props.cookie().secure())
            .sameSite("Lax")
            .path(path);
    }
}
