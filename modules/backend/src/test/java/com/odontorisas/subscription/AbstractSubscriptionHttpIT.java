package com.odontorisas.subscription;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import com.odontorisas.common.Role;
import com.odontorisas.infra.security.TokenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static com.odontorisas.ClinicalSignerFixtures.TODAY_IN_PERU_SQL;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Clínicas, sesiones y una plataforma para los tests HTTP de suscripciones. La aplicación conecta como en producción
 * (sin superusuario). El reloj es el real: los estados se fabrican moviendo, como dueño, el fin de la prueba.
 */
@AutoConfigureMockMvc
abstract class AbstractSubscriptionHttpIT extends AbstractTenantAwareIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokenService;

    record Clinic(long orgId, long adminId, String admin, long memberId, String member) {}

    /** {@code trialDays}: días que faltan para que termine la prueba; −8 = primer día en solo lectura. */
    Clinic clinic(int trialDays) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            String suffix = UUID.randomUUID().toString();
            long orgId = id(s, "INSERT INTO organizations (name, slug, trial_ends_on) VALUES ('Clínica', 'http-" + suffix
                + "', " + TODAY_IN_PERU_SQL + " + " + trialDays + ") RETURNING id");
            s.execute("INSERT INTO organization_settings (organization_id) VALUES (" + orgId + ")");
            long admin = member(s, orgId, "adm-" + suffix, Role.ADMIN);
            long member = member(s, orgId, "mem-" + suffix, Role.MEMBER);
            return new Clinic(orgId, admin, token(admin, orgId, Role.ADMIN), member, token(member, orgId, Role.MEMBER));
        }
    }

    private long member(Statement s, long orgId, String email, Role role) throws SQLException {
        long userId = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('" + email
            + "@test.local', 'x', 'Persona') RETURNING id");
        s.execute("INSERT INTO memberships (user_id, organization_id, role, status) VALUES (" + userId + ", " + orgId
            + ", '" + role + "', 'ACTIVE')");
        return userId;
    }

    private String token(long userId, long orgId, Role role) {
        return tokenService.issueAccessToken(userId, "persona@test.local", orgId, role);
    }

    String platformToken() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            long userId = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('plat-" + UUID.randomUUID()
                + "@test.local', 'x', 'Plataforma') RETURNING id");
            s.execute("INSERT INTO platform_admins (user_id) VALUES (" + userId + ")");
            return tokenService.issuePlatformAccessToken(userId, "plataforma@test.local");
        }
    }

    void moveTrial(long orgId, int trialDays) throws SQLException {
        asOwner("UPDATE organizations SET trial_ends_on = " + TODAY_IN_PERU_SQL + " + " + trialDays + " WHERE id = " + orgId);
    }

    void asOwner(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    long countAsOwner(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, sql);
        }
    }

    static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
        var builder = request(method, path);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(builder);
    }
}
