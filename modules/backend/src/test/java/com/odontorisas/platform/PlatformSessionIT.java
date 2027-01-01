package com.odontorisas.platform;

import com.jayway.jsonpath.JsonPath;
import com.odontorisas.AbstractIntegrationTest;
import com.odontorisas.infra.security.PlatformBootstrapProperties;
import com.odontorisas.persistence.repository.PlatformAdminRepository;
import com.odontorisas.persistence.repository.UserRepository;
import com.odontorisas.service.platform.PlatformAdminBootstrapRunner;
import com.odontorisas.service.staff.InvitationMailer;
import com.odontorisas.service.staff.InvitationMailer.InvitationMail;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sesión renovable de plataforma (add-platform-console, delta de authentication) a nivel HTTP contra PostgreSQL
 * real: cookie propia, 8 h absolutas, rotación, cierre, tipos que no se cruzan y convivencia con la sesión de
 * clínica. Se salta sin Docker; corre en CI.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PlatformSessionIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "plataforma-123";
    private static final String PLATFORM_COOKIE = "platform_refresh_token";
    private static final String CLINIC_COOKIE = "refresh_token";

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired PlatformAdminRepository platformAdmins;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean InvitationMailer mailer;

    private String platformEmail;

    @BeforeEach
    void bootstrapPlatformAdmin() {
        reset(mailer);
        platformEmail = unique("root");
        var runner = new PlatformAdminBootstrapRunner(
            new PlatformBootstrapProperties(true, platformEmail, "Plataforma", PASSWORD),
            users, platformAdmins, passwordEncoder);
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> runner.run(null));
    }

    // ---------------------------------------------------------------- Sesión renovable de plataforma

    @Test
    void login_sets_the_platform_cookie_with_its_own_name_path_and_eight_hours() throws Exception {
        MockHttpServletResponse response = platformLogin(platformEmail);

        String setCookie = setCookie(response, PLATFORM_COOKIE);
        assertThat(setCookie).contains("Path=/api/platform/auth", "HttpOnly", "SameSite=Lax");
        assertThat(maxAge(setCookie)).isBetween(8 * 3600L - 60, 8 * 3600L);
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CLINIC_COOKIE + "="));
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.email")).isEqualTo(platformEmail);
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.sessionExpiresAt")).isNotBlank();
    }

    @Test
    void rejected_login_sets_no_cookie() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(post("/platform/auth/login")
                .contentType(MediaType.APPLICATION_JSON).content(credentials(platformEmail, "incorrecta")))
            .andExpect(status().isUnauthorized()).andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
    }

    // ---------------------------------------------------------------- Renovación de la sesión de plataforma

    @Test
    void refresh_rotates_the_cookie_keeps_the_expiry_and_the_old_token_no_longer_works() throws Exception {
        String first = platformCookieValue(platformLogin(platformEmail));
        Timestamp expiryBefore = platformExpiry(platformEmail);

        MockHttpServletResponse refreshed = platformRefresh(first).andExpect(status().isOk()).andReturn().getResponse();
        String second = cookieValue(setCookie(refreshed, PLATFORM_COOKIE));

        assertThat(second).isNotEqualTo(first);
        assertThat(platformExpiry(platformEmail)).isEqualTo(expiryBefore); // no se alarga
        assertThat((String) JsonPath.read(refreshed.getContentAsString(), "$.accessToken")).isNotBlank();
        platformRefresh(first).andExpect(status().isUnauthorized()); // ya usado
    }

    @Test
    void refresh_after_eight_hours_is_rejected_and_clears_the_cookie() throws Exception {
        String raw = platformCookieValue(platformLogin(platformEmail));
        jdbc.update("UPDATE refresh_tokens SET expires_at = now() - interval '1 second' "
            + "WHERE kind = 'PLATFORM' AND user_id = ?", userId(platformEmail));

        MockHttpServletResponse response = platformRefresh(raw)
            .andExpect(status().isUnauthorized()).andReturn().getResponse();

        String cleared = setCookie(response, PLATFORM_COOKIE);
        assertThat(maxAge(cleared)).isZero();
        assertThat(cleared).contains("Path=/api/platform/auth");
    }

    @Test
    void refresh_of_an_identity_that_is_no_longer_platform_admin_is_rejected() throws Exception {
        String raw = platformCookieValue(platformLogin(platformEmail));
        jdbc.update("DELETE FROM platform_admins WHERE user_id = ?", userId(platformEmail));

        platformRefresh(raw).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- Cierre de la sesión de plataforma

    @Test
    void logout_revokes_the_platform_token_and_clears_only_its_cookie() throws Exception {
        String raw = platformCookieValue(platformLogin(platformEmail));

        MockHttpServletResponse response = mockMvc.perform(post("/platform/auth/logout")
                .cookie(new Cookie(PLATFORM_COOKIE, raw)))
            .andExpect(status().isNoContent()).andReturn().getResponse();

        assertThat(maxAge(setCookie(response, PLATFORM_COOKIE))).isZero();
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CLINIC_COOKIE + "="));
        platformRefresh(raw).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- Sesiones de clínica y de plataforma separadas

    @Test
    void clinic_refresh_token_does_not_renew_a_platform_session() throws Exception {
        String clinicRaw = clinicAdmin("Clínica Cruce 1").clinicRefresh();

        platformRefresh(clinicRaw).andExpect(status().isUnauthorized());
        clinicRefresh(clinicRaw).andExpect(status().isOk()); // sigue vigente para la clínica
    }

    @Test
    void platform_refresh_token_does_not_renew_a_clinic_session() throws Exception {
        String platformRaw = platformCookieValue(platformLogin(platformEmail));

        clinicRefresh(platformRaw).andExpect(status().isUnauthorized());
        platformRefresh(platformRaw).andExpect(status().isOk()); // sigue vigente para la plataforma
    }

    @Test
    void clinic_logout_with_a_platform_token_leaves_it_alive() throws Exception {
        String platformRaw = platformCookieValue(platformLogin(platformEmail));

        mockMvc.perform(post("/auth/logout").cookie(new Cookie(CLINIC_COOKIE, platformRaw)))
            .andExpect(status().isNoContent());

        platformRefresh(platformRaw).andExpect(status().isOk());
    }

    @Test
    void platform_logout_with_a_clinic_token_leaves_it_alive() throws Exception {
        String clinicRaw = clinicAdmin("Clínica Cruce 2").clinicRefresh();

        mockMvc.perform(post("/platform/auth/logout").cookie(new Cookie(PLATFORM_COOKIE, clinicRaw)))
            .andExpect(status().isNoContent());

        clinicRefresh(clinicRaw).andExpect(status().isOk());
    }

    /** Scenario: Las dos sesiones conviven (y La sesión de clínica sigue abierta tras el logout de plataforma). */
    @Test
    void both_sessions_of_the_same_identity_coexist() throws Exception {
        ClinicAdmin both = clinicAdmin("Clínica Doble");
        makePlatformAdmin(both.email());
        String platformRaw = platformCookieValue(platformLogin(both.email()));

        String clinicNext = cookieValue(setCookie(
            clinicRefresh(both.clinicRefresh()).andExpect(status().isOk()).andReturn().getResponse(), CLINIC_COOKIE));
        String platformNext = cookieValue(setCookie(
            platformRefresh(platformRaw).andExpect(status().isOk()).andReturn().getResponse(), PLATFORM_COOKIE));

        mockMvc.perform(post("/platform/auth/logout").cookie(new Cookie(PLATFORM_COOKIE, platformNext)))
            .andExpect(status().isNoContent());
        clinicRefresh(clinicNext).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- El cambio de contraseña cierra también la plataforma

    @Test
    void changing_the_password_from_the_clinic_closes_the_platform_session() throws Exception {
        ClinicAdmin both = clinicAdmin("Clínica Clave");
        makePlatformAdmin(both.email());
        String platformRaw = platformCookieValue(platformLogin(both.email()));

        MockHttpServletResponse changed = mockMvc.perform(post("/auth/password")
                .header("Authorization", "Bearer " + both.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"otra-clave-456\"}"))
            .andExpect(status().isOk()).andReturn().getResponse();

        platformRefresh(platformRaw).andExpect(status().isUnauthorized());
        clinicRefresh(cookieValue(setCookie(changed, CLINIC_COOKIE))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- migración V38

    @Test
    void existing_rows_default_to_clinic_and_the_kind_is_checked() {
        long user = userId(platformEmail);
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now())",
            user, "hash-" + UUID.randomUUID());

        List<String> kinds = jdbc.queryForList(
            "SELECT kind FROM refresh_tokens WHERE user_id = ? AND token_hash LIKE 'hash-%'", String.class, user);
        assertThat(kinds).containsOnly("CLINIC");
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO refresh_tokens (user_id, token_hash, expires_at, kind) VALUES (?, ?, now(), 'OTRO')",
                user, "hash-" + UUID.randomUUID()))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------------------------------------------------------------- alta: correo ≤ 254

    @Test
    void admin_email_longer_than_254_is_rejected_before_the_database() throws Exception {
        String token = JsonPath.read(platformLogin(platformEmail).getContentAsString(), "$.accessToken");
        String longEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(59) + ".pe";
        assertThat(longEmail).hasSize(255);

        mockMvc.perform(post("/platform/organizations").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"organizationName\":\"Clínica Larga\",\"adminEmail\":\"" + longEmail + "\"}"))
            .andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM organizations WHERE name = 'Clínica Larga'",
            Integer.class)).isZero();
    }

    // ---------------------------------------------------------------- helpers

    private record ClinicAdmin(String email, String accessToken, String clinicRefresh) {}

    private ClinicAdmin clinicAdmin(String organizationName) throws Exception {
        String token = JsonPath.read(platformLogin(platformEmail).getContentAsString(), "$.accessToken");
        String adminEmail = unique("admin");
        mockMvc.perform(post("/platform/organizations").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"organizationName\":\"" + organizationName + "\",\"adminEmail\":\"" + adminEmail + "\"}"))
            .andExpect(status().isCreated());
        ArgumentCaptor<InvitationMail> captor = ArgumentCaptor.forClass(InvitationMail.class);
        verify(mailer).send(captor.capture());
        InvitationMail mail = captor.getValue();
        mockMvc.perform(post("/auth/invitations/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + mail.rawToken() + "\",\"email\":\"" + mail.recipient()
                    + "\",\"code\":\"" + mail.verificationCode() + "\"}"))
            .andExpect(status().isNoContent());
        MockHttpServletResponse registered = mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + mail.rawToken() + "\",\"email\":\"" + mail.recipient()
                    + "\",\"password\":\"" + PASSWORD + "\",\"fullName\":\"Ana Admin\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse();
        reset(mailer);
        return new ClinicAdmin(adminEmail, JsonPath.read(registered.getContentAsString(), "$.accessToken"),
            cookieValue(setCookie(registered, CLINIC_COOKIE)));
    }

    private void makePlatformAdmin(String email) {
        jdbc.update("INSERT INTO platform_admins (user_id) VALUES (?)", userId(email));
    }

    private MockHttpServletResponse platformLogin(String email) throws Exception {
        return mockMvc.perform(post("/platform/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse();
    }

    private org.springframework.test.web.servlet.ResultActions platformRefresh(String raw) throws Exception {
        return mockMvc.perform(post("/platform/auth/refresh").cookie(new Cookie(PLATFORM_COOKIE, raw)));
    }

    private org.springframework.test.web.servlet.ResultActions clinicRefresh(String raw) throws Exception {
        return mockMvc.perform(post("/auth/refresh").cookie(new Cookie(CLINIC_COOKIE, raw)));
    }

    private String platformCookieValue(MockHttpServletResponse response) {
        return cookieValue(setCookie(response, PLATFORM_COOKIE));
    }

    private static String setCookie(MockHttpServletResponse response, String name) {
        return response.getHeaders("Set-Cookie").stream()
            .filter(c -> c.startsWith(name + "="))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Sin Set-Cookie " + name + ": " + response.getHeaders("Set-Cookie")));
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    private static long maxAge(String setCookie) {
        for (String part : setCookie.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("Max-Age=")) {
                return Long.parseLong(trimmed.substring("Max-Age=".length()));
            }
        }
        throw new AssertionError("Sin Max-Age: " + setCookie);
    }

    private Timestamp platformExpiry(String email) {
        return jdbc.queryForObject("SELECT expires_at FROM refresh_tokens WHERE kind = 'PLATFORM' AND user_id = ?",
            Timestamp.class, userId(email));
    }

    private long userId(String email) {
        Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
        return id == null ? 0 : id;
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@platform.test";
    }
}
