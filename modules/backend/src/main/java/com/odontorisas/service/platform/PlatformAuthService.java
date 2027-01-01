package com.odontorisas.service.platform;

import com.odontorisas.common.SessionKind;
import com.odontorisas.common.UserStatus;
import com.odontorisas.infra.security.TokenService;
import com.odontorisas.persistence.entity.RefreshToken;
import com.odontorisas.persistence.entity.User;
import com.odontorisas.persistence.repository.PlatformAdminRepository;
import com.odontorisas.persistence.repository.RefreshTokenRepository;
import com.odontorisas.persistence.repository.UserRepository;
import com.odontorisas.service.auth.InvalidCredentialsException;
import com.odontorisas.service.auth.InvalidRefreshTokenException;
import com.odontorisas.service.auth.LoginAttemptService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Sesión de plataforma: login, renovación y cierre. Aplica el mismo bloqueo por intentos fallidos que el login de
 * clínica ({@code AuthService.login}): es la cuenta con más privilegios del sistema.
 *
 * <p>La sesión dura {@code platform-session-ttl} (8 h) desde el login y <b>no se extiende</b>: cada rotación copia
 * el vencimiento del token anterior (add-platform-console design.md D2). Los tokens son de tipo
 * {@link SessionKind#PLATFORM} y solo se buscan o borran con ese tipo (D1).
 */
@Service
@Transactional
public class PlatformAuthService {

    private final UserRepository users;
    private final PlatformAdminRepository platformAdmins;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginAttemptService loginAttemptService;
    private final Clock clock;
    private final Duration sessionTtl;
    /** Hash con el que se compara cuando no hay cuenta que comparar (D10): reduce el canal temporal del login. */
    private final String decoyHash;

    public PlatformAuthService(UserRepository users, PlatformAdminRepository platformAdmins,
                               RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                               TokenService tokenService, LoginAttemptService loginAttemptService, Clock clock,
                               @Value("${app.security.platform-session-ttl:PT8H}") Duration sessionTtl) {
        this.users = users;
        this.platformAdmins = platformAdmins;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.loginAttemptService = loginAttemptService;
        this.clock = clock;
        this.sessionTtl = sessionTtl;
        this.decoyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public PlatformSession login(String email, String password) {
        Optional<User> candidate = users.findByEmail(email.trim().toLowerCase())
            .filter(found -> found.getStatus() == UserStatus.ACTIVE)
            .filter(found -> platformAdmins.existsById(found.getId()));
        Instant now = clock.instant();
        if (candidate.isEmpty()
                || (candidate.get().getLockedUntil() != null && candidate.get().getLockedUntil().isAfter(now))) {
            passwordEncoder.matches(password, decoyHash); // mismo costo de BCrypt que una clave mal (D10)
            throw new InvalidCredentialsException();
        }
        User user = candidate.get();
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            loginAttemptService.recordFailure(user.getId());
            throw new InvalidCredentialsException();
        }
        if (users.resetLoginAttemptsIfNotLocked(user.getId(), user.getPasswordHash(), now) == 0) {
            throw new InvalidCredentialsException();
        }
        return issue(user, now.plus(sessionTtl));
    }

    /**
     * Rota el token de refresco de plataforma. Rechaza el que no existe como {@link SessionKind#PLATFORM}, está
     * revocado, venció (también en el instante exacto) o ya se usó, y la identidad que ya no está activa o ya no
     * es administradora de plataforma.
     */
    public PlatformSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        String tokenHash = tokenService.hashRefreshToken(rawRefreshToken);
        RefreshToken stored = refreshTokens.findByTokenHashAndKind(tokenHash, SessionKind.PLATFORM)
            .orElseThrow(InvalidRefreshTokenException::new);
        if (stored.isRevoked() || !stored.getExpiresAt().isAfter(clock.instant())) {
            throw new InvalidRefreshTokenException();
        }
        User user = stored.getUser();
        if (user.getStatus() != UserStatus.ACTIVE || !platformAdmins.existsById(user.getId())) {
            throw new InvalidRefreshTokenException();
        }
        // Como en la clínica: serializa con un cambio de contraseña, que borra también este token.
        users.lockForShare(user.getId());
        if (refreshTokens.deleteByTokenHashAndKind(tokenHash, SessionKind.PLATFORM) == 0) {
            throw new InvalidRefreshTokenException();
        }
        return issue(user, stored.getExpiresAt());
    }

    /** Idempotente. Solo cierra una sesión de plataforma: un token de clínica presentado aquí no se toca. */
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHashAndKind(tokenService.hashRefreshToken(rawRefreshToken), SessionKind.PLATFORM)
            .ifPresent(refreshTokens::delete);
    }

    private PlatformSession issue(User user, Instant refreshExpiresAt) {
        String rawRefresh = tokenService.generateRefreshTokenValue();
        refreshTokens.save(RefreshToken.builder()
            .user(user)
            .tokenHash(tokenService.hashRefreshToken(rawRefresh))
            .expiresAt(refreshExpiresAt)
            .revoked(false)
            .kind(SessionKind.PLATFORM)
            .build());
        return new PlatformSession(tokenService.issuePlatformAccessToken(user.getId(), user.getEmail()),
            rawRefresh, refreshExpiresAt, user.getEmail());
    }
}
