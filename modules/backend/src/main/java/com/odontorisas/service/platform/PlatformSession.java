package com.odontorisas.service.platform;

import java.time.Instant;

/**
 * Resultado de iniciar o renovar la sesión de plataforma (add-platform-console design.md D2): el token de acceso
 * para la respuesta, el de refresco en claro con su vencimiento (que la presentación pone en la cookie) y el correo.
 */
public record PlatformSession(String accessToken, String refreshToken, Instant refreshExpiresAt, String email) {}
