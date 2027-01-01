package com.odontorisas.presentation.controller;

import com.odontorisas.infra.security.RefreshCookieFactory;
import com.odontorisas.presentation.ProblemDetails;
import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.LoginRequest;
import com.odontorisas.presentation.dto.PlatformAuthResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.auth.InvalidRefreshTokenException;
import com.odontorisas.service.platform.PlatformAuthService;
import com.odontorisas.service.platform.PlatformSession;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sesión de plataforma. El access token no lleva {@code oid} y solo vale en {@code /platform/**}. El de refresco
 * va en la cookie {@code platform_refresh_token} ({@code Path=<base>/platform/auth}), separada de la de la clínica,
 * y la sesión dura 8 h desde el login sin extenderse (add-platform-console design.md D2, D3).
 *
 * <p>Las tres rutas son públicas ({@code PublicPaths}): la renovación y el cierre los autentica la cookie.
 */
@RestController
@RequestMapping("/platform/auth")
@Tag(name = "platform", description = "Administración global de plataforma")
public class PlatformAuthController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final PlatformAuthService service;
    private final RefreshCookieFactory cookies;

    public PlatformAuthController(PlatformAuthService service, RefreshCookieFactory cookies) {
        this.service = service;
        this.cookies = cookies;
    }

    /** El 401 es semántico (credenciales inválidas o bloqueo): la ruta es pública, se declara aquí. */
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sesión de plataforma iniciada; se pone la cookie de refresco.",
            content = @Content(mediaType = "application/json",
                schema = @Schema(implementation = PlatformAuthResponse.class))),
        @ApiResponse(responseCode = "400", description = "Campos inválidos.",
            content = @Content(mediaType = PROBLEM_JSON,
                schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "401",
            description = "Correo o contraseña incorrectos, la identidad no es administradora de plataforma, "
                + "o está bloqueada temporalmente por intentos fallidos.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/login")
    public ResponseEntity<PlatformAuthResponse> platformLogin(@Valid @RequestBody LoginRequest request) {
        return sessionResponse(service.login(request.email(), request.password()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sesión renovada; se rota la cookie de refresco de plataforma.",
            content = @Content(mediaType = "application/json",
                schema = @Schema(implementation = PlatformAuthResponse.class))),
        @ApiResponse(responseCode = "401",
            description = "Falta la cookie, o es inválida, está revocada, ya se usó o la sesión llegó a sus 8 horas, "
                + "o la cuenta ya no es administradora de plataforma. Borra la cookie.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/refresh")
    public ResponseEntity<PlatformAuthResponse> platformRefresh(
            @CookieValue(name = "${app.security.cookie.platform-refresh-name:platform_refresh_token}", required = false)
            String refreshToken) {
        return sessionResponse(service.refresh(refreshToken));
    }

    /** Devuelve <b>204</b> (sin cuerpo). No toca la cookie ni la sesión de la clínica. */
    @ApiResponse(responseCode = "204", description = "Sesión de plataforma cerrada; la cookie se invalida.")
    @PostMapping("/logout")
    public ResponseEntity<Void> platformLogout(
            @CookieValue(name = "${app.security.cookie.platform-refresh-name:platform_refresh_token}", required = false)
            String refreshToken) {
        service.logout(refreshToken);
        return ResponseEntity.noContent()
            .header(HttpHeaders.SET_COOKIE, cookies.clearPlatform().toString())
            .build();
    }

    /** Un refresco rechazado borra la cookie: no tiene sentido que el navegador la siga mandando. */
    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ResponseEntity<ProblemDetail> rejectedRefresh(InvalidRefreshTokenException ex) {
        return ResponseEntity.status(ex.getStatus())
            .header(HttpHeaders.SET_COOKIE, cookies.clearPlatform().toString())
            .body(ProblemDetails.of(ex.getStatus(), ex.getErrorType(), ex.getMessage()));
    }

    private ResponseEntity<PlatformAuthResponse> sessionResponse(PlatformSession session) {
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE,
                cookies.createPlatform(session.refreshToken(), session.refreshExpiresAt()).toString())
            .body(PlatformAuthResponse.from(session));
    }
}
