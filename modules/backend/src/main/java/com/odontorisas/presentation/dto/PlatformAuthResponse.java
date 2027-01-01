package com.odontorisas.presentation.dto;

import com.odontorisas.service.platform.PlatformSession;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Sesión de plataforma iniciada o renovada. El token de refresco no viaja en el cuerpo: va en la cookie
 * {@code platform_refresh_token} (add-platform-console design.md D3).
 */
public record PlatformAuthResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String accessToken,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Correo de la cuenta de plataforma.")
    String email,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Fin de la sesión: 8 horas desde el login, no se extiende al renovar.")
    Instant sessionExpiresAt
) {
    public static PlatformAuthResponse from(PlatformSession session) {
        return new PlatformAuthResponse(session.accessToken(), session.email(), session.refreshExpiresAt());
    }
}
