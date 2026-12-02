package com.odontorisas.treatment;

import com.jayway.jsonpath.JsonPath;
import com.odontorisas.AbstractIntegrationTest;
import com.odontorisas.ClinicalSignerFixtures;
import com.odontorisas.common.Role;
import com.odontorisas.infra.security.AccessClaims;
import com.odontorisas.infra.security.TokenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Clínicas, miembros y procedimientos para los tests HTTP de add-treatments. Cada clínica nace por el registro real
 * (su {@code ADMIN} recibe un token) y con un paciente activo; el {@code ADMIN} queda con capacidad clínica salvo que
 * se pida lo contrario.
 */
public abstract class TreatmentHttpTestBase extends AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected TokenService tokenService;

    public record Clinic(String bearer, long orgId, long adminId, long patientId) {}

    public record Member(String bearer, long userId) {}

    protected Clinic clinic(String name, boolean adminCanSign) throws Exception {
        String email = "tr-" + UUID.randomUUID() + "@clinica.test";
        MvcResult result = mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(invitedAdminRegisterBody(name, email, "password123", "Dra. Admin")))
            .andExpect(status().isCreated())
            .andReturn();
        String token = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.accessToken");
        AccessClaims claims = tokenService.verifyAccessToken(token);
        long patientId;
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            if (adminCanSign) {
                ClinicalSignerFixtures.enableSigner(owner, claims.userId(), claims.organizationId());
            }
            patientId = id(s, "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, "
                + "updated_by) VALUES (" + claims.organizationId() + ", 'Paciente', '1990-01-01', 'ACTIVE', "
                + claims.userId() + ", " + claims.userId() + ") RETURNING id");
        }
        return new Clinic("Bearer " + token, claims.organizationId(), claims.userId(), patientId);
    }

    /** Un {@code MEMBER} activo de la clínica, con o sin capacidad clínica. */
    protected Member member(Clinic clinic, boolean canSign) throws SQLException {
        String email = "tr-m-" + UUID.randomUUID() + "@clinica.test";
        long userId;
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            userId = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('" + email
                + "', 'x', 'Recepción') RETURNING id");
            s.execute("INSERT INTO memberships (user_id, organization_id, role, status) VALUES (" + userId + ", "
                + clinic.orgId() + ", 'MEMBER', 'ACTIVE')");
            if (canSign) {
                ClinicalSignerFixtures.enableSigner(owner, userId, clinic.orgId());
            }
        }
        return new Member("Bearer " + tokenService.issueAccessToken(userId, email, clinic.orgId(), Role.MEMBER), userId);
    }

    protected long procedure(Clinic clinic, String name, String code, String price, boolean active) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, "INSERT INTO treatment_procedure (organization_id, name, code, price, active, created_by, "
                + "updated_by) VALUES (" + clinic.orgId() + ", '" + name + "', " + (code == null ? "NULL" : "'" + code + "'")
                + ", " + price + ", " + active + ", " + clinic.adminId() + ", " + clinic.adminId() + ") RETURNING id");
        }
    }

    protected long patient(Clinic clinic, String status) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) "
                + "VALUES (" + clinic.orgId() + ", 'Otro paciente', '1990-01-01', '" + status + "', " + clinic.adminId()
                + ", " + clinic.adminId() + ") RETURNING id");
        }
    }

    /** Historia Clínica del paciente; sellada ({@code COMPLETED}, con la foto del firmante que exige V30) o en borrador. */
    protected void history(Clinic clinic, long patientId, boolean sealed) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute("INSERT INTO historia_clinica (organization_id, patient_id, created_by, updated_by) VALUES ("
                + clinic.orgId() + ", " + patientId + ", " + clinic.adminId() + ", " + clinic.adminId() + ")");
            if (sealed) {
                s.execute("UPDATE historia_clinica SET status = 'COMPLETED', completed_at = now(), completed_by = "
                    + "created_by, signer_full_name = 'Dra. Prueba', signer_cop_number = '12345', "
                    + "signer_licensed_until = current_date WHERE patient_id = " + patientId);
            }
        }
    }

    /** Nota de consulta abierta del paciente. */
    protected long note(Clinic clinic, long patientId) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, "INSERT INTO consultation_note (organization_id, patient_id, attended_at, created_by, updated_by) "
                + "VALUES (" + clinic.orgId() + ", " + patientId + ", now(), " + clinic.adminId() + ", "
                + clinic.adminId() + ") RETURNING id");
        }
    }

    protected static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    protected static long idOf(MvcResult result) throws Exception {
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id"))
            .longValue();
    }
}
