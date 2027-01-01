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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Sesión de plataforma a nivel de lógica (add-platform-console, delta de authentication): 8 h absolutas, rotación
 * que hereda el vencimiento, tokens siempre de tipo {@code PLATFORM} y hash señuelo en los rechazos del login.
 */
@ExtendWith(MockitoExtension.class)
class PlatformAuthServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-04T15:00:00Z");
    private static final Duration TTL = Duration.ofHours(8);
    private static final String DECOY = "decoy-hash";

    @Mock UserRepository users;
    @Mock PlatformAdminRepository platformAdmins;
    @Mock RefreshTokenRepository refreshTokens;
    @Mock PasswordEncoder passwordEncoder;
    @Mock TokenService tokenService;
    @Mock LoginAttemptService loginAttemptService;
    @Mock Clock clock;

    private PlatformAuthService service;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn(DECOY);
        service = new PlatformAuthService(users, platformAdmins, refreshTokens, passwordEncoder, tokenService,
            loginAttemptService, clock, TTL);
        lenient().when(clock.instant()).thenReturn(NOW);
        lenient().when(tokenService.hashRefreshToken(anyString())).thenAnswer(i -> "hash-" + i.getArgument(0));
        lenient().when(tokenService.generateRefreshTokenValue()).thenReturn("raw-nuevo");
        lenient().when(tokenService.issuePlatformAccessToken(anyLong(), anyString())).thenReturn("access");
    }

    private static User admin() {
        return User.builder().id(1L).email("root@dentdesk.test").passwordHash("hash-real")
            .status(UserStatus.ACTIVE).build();
    }

    // ------------------------------------------------------------------ login

    /** Scenario: Login de plataforma emite la cookie de refresco (8 h). */
    @Test
    void login_issues_platform_refresh_token_for_eight_hours() {
        when(users.findByEmail("root@dentdesk.test")).thenReturn(Optional.of(admin()));
        when(platformAdmins.existsById(1L)).thenReturn(true);
        when(passwordEncoder.matches("clave", "hash-real")).thenReturn(true);
        when(users.resetLoginAttemptsIfNotLocked(1L, "hash-real", NOW)).thenReturn(1);

        PlatformSession session = service.login(" Root@Dentdesk.test ", "clave");

        assertThat(session.refreshExpiresAt()).isEqualTo(NOW.plus(TTL));
        assertThat(session.email()).isEqualTo("root@dentdesk.test");
        RefreshToken saved = savedToken();
        assertThat(saved.getKind()).isEqualTo(SessionKind.PLATFORM);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(TTL));
    }

    /** Scenario: Login de plataforma rechazado (sin cuenta) — compara contra el señuelo (D10). */
    @Test
    void login_of_unknown_account_checks_the_decoy_and_issues_nothing() {
        when(users.findByEmail("nadie@x.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("nadie@x.test", "clave"))
            .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches("clave", DECOY);
        verify(refreshTokens, never()).save(any());
    }

    @Test
    void login_of_account_that_is_not_platform_checks_the_decoy() {
        when(users.findByEmail("root@dentdesk.test")).thenReturn(Optional.of(admin()));
        when(platformAdmins.existsById(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.login("root@dentdesk.test", "clave"))
            .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches("clave", DECOY);
        verify(passwordEncoder, never()).matches("clave", "hash-real");
    }

    @Test
    void login_of_inactive_account_checks_the_decoy() {
        User disabled = admin();
        disabled.setStatus(UserStatus.DISABLED);
        when(users.findByEmail("root@dentdesk.test")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.login("root@dentdesk.test", "clave"))
            .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches("clave", DECOY);
    }

    @Test
    void login_of_locked_account_checks_the_decoy_without_counting_a_failure() {
        User locked = admin();
        locked.setLockedUntil(NOW.plusSeconds(60));
        when(users.findByEmail("root@dentdesk.test")).thenReturn(Optional.of(locked));
        when(platformAdmins.existsById(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.login("root@dentdesk.test", "clave"))
            .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches("clave", DECOY);
        verify(loginAttemptService, never()).recordFailure(anyLong());
    }

    @Test
    void login_with_wrong_password_counts_the_failure_and_issues_nothing() {
        when(users.findByEmail("root@dentdesk.test")).thenReturn(Optional.of(admin()));
        when(platformAdmins.existsById(1L)).thenReturn(true);
        when(passwordEncoder.matches("mala", "hash-real")).thenReturn(false);

        assertThatThrownBy(() -> service.login("root@dentdesk.test", "mala"))
            .isInstanceOf(InvalidCredentialsException.class);
        verify(loginAttemptService).recordFailure(1L);
        verify(refreshTokens, never()).save(any());
    }

    // ------------------------------------------------------------------ refresh

    private RefreshToken stored(Instant expiresAt) {
        return RefreshToken.builder().id(9L).user(admin()).tokenHash("hash-raw")
            .expiresAt(expiresAt).revoked(false).kind(SessionKind.PLATFORM).build();
    }

    /** Scenario: Renovación correcta + La renovación no alarga la sesión (7 h después del login). */
    @Test
    void refresh_seven_hours_later_rotates_keeping_the_original_expiry() {
        Instant loginExpiry = NOW.plus(Duration.ofHours(1)); // login hace 7 h
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM))
            .thenReturn(Optional.of(stored(loginExpiry)));
        when(platformAdmins.existsById(1L)).thenReturn(true);
        when(refreshTokens.deleteByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(1);

        PlatformSession session = service.refresh("raw");

        assertThat(session.refreshExpiresAt()).isEqualTo(loginExpiry);
        assertThat(savedToken().getExpiresAt()).isEqualTo(loginExpiry);
        assertThat(savedToken().getKind()).isEqualTo(SessionKind.PLATFORM);
        verify(users).lockForShare(1L);
    }

    /** Scenario: La sesión de plataforma llegó a las 8 horas. */
    @Test
    void refresh_after_eight_hours_is_rejected() {
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM))
            .thenReturn(Optional.of(stored(NOW.minusSeconds(1))));

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokens, never()).save(any());
    }

    /** Scenario: Token que vence en ese mismo instante. */
    @Test
    void refresh_with_token_expiring_at_this_instant_is_rejected() {
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM))
            .thenReturn(Optional.of(stored(NOW)));

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokens, never()).save(any());
    }

    /** Scenario: La cuenta dejó de ser administradora de plataforma. */
    @Test
    void refresh_of_account_no_longer_platform_admin_is_rejected() {
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM))
            .thenReturn(Optional.of(stored(NOW.plusSeconds(600))));
        when(platformAdmins.existsById(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokens, never()).deleteByTokenHashAndKind(anyString(), any());
    }

    @Test
    void refresh_of_inactive_account_is_rejected() {
        RefreshToken token = stored(NOW.plusSeconds(600));
        token.getUser().setStatus(UserStatus.DISABLED);
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    /** Scenario: Token de refresco ya usado (la rotación lo borró, o lo consumió otra petición). */
    @Test
    void refresh_with_token_already_used_is_rejected() {
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refresh_losing_a_concurrent_rotation_is_rejected() {
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM))
            .thenReturn(Optional.of(stored(NOW.plusSeconds(600))));
        when(platformAdmins.existsById(1L)).thenReturn(true);
        when(refreshTokens.deleteByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(0);

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokens, never()).save(any());
    }

    @Test
    void refresh_with_revoked_token_is_rejected() {
        RefreshToken token = stored(NOW.plusSeconds(600));
        token.setRevoked(true);
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.refresh("raw")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refresh_without_token_is_rejected() {
        assertThatThrownBy(() -> service.refresh(" ")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    // ------------------------------------------------------------------ logout

    /** Scenario: Logout de plataforma — solo busca tokens de plataforma. */
    @Test
    void logout_deletes_only_a_platform_token() {
        RefreshToken token = stored(NOW.plusSeconds(600));
        when(refreshTokens.findByTokenHashAndKind("hash-raw", SessionKind.PLATFORM)).thenReturn(Optional.of(token));

        service.logout("raw");

        verify(refreshTokens).delete(token);
        verify(refreshTokens, never()).findByTokenHashAndKind(anyString(), eq(SessionKind.CLINIC));
    }

    @Test
    void logout_without_token_is_a_noop() {
        service.logout(null);
        verify(refreshTokens, never()).delete(any());
    }

    private RefreshToken savedToken() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(captor.capture());
        return captor.getValue();
    }
}
