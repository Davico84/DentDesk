package com.odontorisas.subscription;

import com.jayway.jsonpath.JsonPath;
import com.odontorisas.ClinicalSignerFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Connection;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Solo lectura por impago", "La lectura nunca se corta" y "La cuenta personal sigue operativa" (add-subscriptions D5),
 * por HTTP y con la aplicación conectada como en producción. Que ninguna escritura escape lo prueba
 * {@link SubscriptionRouteCoverageIT}.
 */
@SpringBootTest
class SubscriptionReadOnlyIT extends AbstractSubscriptionHttpIT {

    private static final String NEW_PATIENT =
        "{\"fullName\":\"Ada Lovelace\",\"birthDate\":\"1990-01-01\",\"phone\":\"+51988877766\"}";

    @Autowired PasswordEncoder passwordEncoder;

    private Clinic blocked;

    @BeforeEach
    void seed() throws Exception {
        blocked = clinic(-8);
    }

    private static ResultActions assertBlocked(ResultActions result) throws Exception {
        return result.andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value(endsWith("/errors/subscription-read-only")))
            .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    private long patient(long orgId, long userId) throws Exception {
        asOwner("INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) VALUES ("
            + orgId + ", 'Paciente', '1990-01-01', 'ACTIVE', " + userId + ", " + userId + ")");
        return countAsOwner("SELECT id FROM patients WHERE organization_id = " + orgId);
    }

    // ---- solo lectura ----

    @Test
    void no_role_can_register_anything_and_nothing_is_saved() throws Exception {
        long patient = patient(blocked.orgId(), blocked.adminId());
        for (String token : new String[] {blocked.admin(), blocked.member()}) {
            assertBlocked(call(POST, "/patients", token, NEW_PATIENT));
            assertBlocked(call(POST, "/appointments", token, "{}"));
            assertBlocked(call(POST, "/patients/" + patient + "/consultation-notes/1/seal", token, "{}"));
            assertBlocked(call(POST, "/patients/" + patient + "/payments", token,
                "{\"amount\":50,\"method\":\"CASH\",\"requestId\":\"" + UUID.randomUUID() + "\"}"));
        }
        assertThat(countAsOwner("SELECT count(*) FROM patients WHERE organization_id = " + blocked.orgId())).isEqualTo(1);
        assertThat(countAsOwner("SELECT count(*) FROM patient_payment WHERE organization_id = " + blocked.orgId())).isZero();
    }

    @Test
    void the_last_day_of_grace_still_registers() throws Exception {
        call(POST, "/patients", clinic(-7).member(), NEW_PATIENT).andExpect(status().isCreated());
    }

    /** El mismo token, sin renovarlo, ve el corte y la reactivación en la petición siguiente. */
    @Test
    void the_cut_and_the_reactivation_apply_to_a_session_already_open() throws Exception {
        Clinic clinic = clinic(0);
        call(POST, "/patients", clinic.member(), NEW_PATIENT).andExpect(status().isCreated());

        moveTrial(clinic.orgId(), -8);
        assertBlocked(call(POST, "/patients", clinic.member(), NEW_PATIENT));

        call(POST, "/platform/organizations/" + clinic.orgId() + "/subscription/courtesies", platformToken(),
            "{\"days\":1,\"reason\":\"Pagó hoy\",\"requestId\":\"" + UUID.randomUUID() + "\"}")
            .andExpect(status().isCreated());
        call(POST, "/patients", clinic.member(), NEW_PATIENT).andExpect(status().isCreated());
    }

    @Test
    void another_clinic_is_not_affected() throws Exception {
        call(POST, "/patients", clinic(10).member(), NEW_PATIENT).andExpect(status().isCreated());
    }

    @Test
    void without_a_session_it_is_still_a_401() throws Exception {
        call(POST, "/patients", null, NEW_PATIENT).andExpect(status().isUnauthorized());
    }

    /** En solo lectura el motivo es la suscripción, aunque además falten datos o el rol. */
    @Test
    void the_reason_wins_over_validation_and_role() throws Exception {
        assertBlocked(call(POST, "/patients", blocked.member(), "{}"));
        assertBlocked(call(HttpMethod.PUT, "/organizations/me/branding", blocked.member(), "{}"));
    }

    // ---- la lectura ----

    @Test
    void reading_keeps_working_with_the_usual_permissions() throws Exception {
        long patient = patient(blocked.orgId(), blocked.adminId());
        try (Connection owner = ownerConnection()) {
            ClinicalSignerFixtures.enableSigner(owner, blocked.adminId(), blocked.orgId());
        }
        asOwner("INSERT INTO historia_clinica (organization_id, patient_id, created_by, updated_by) VALUES ("
            + blocked.orgId() + ", " + patient + ", " + blocked.adminId() + ", " + blocked.adminId() + ")");

        call(GET, "/patients/" + patient, blocked.member(), null).andExpect(status().isOk());
        call(GET, "/patients/" + patient + "/account", blocked.member(), null).andExpect(status().isOk());
        call(GET, "/patients/" + patient + "/treatment-plans", blocked.admin(), null).andExpect(status().isOk());
        call(GET, "/patients/" + patient + "/clinical-history", blocked.admin(), null).andExpect(status().isOk());
        // Sin capacidad clínica se deniega como siempre, no por la suscripción: igual que en una clínica al día.
        call(GET, "/patients/" + patient + "/treatment-plans", blocked.member(), null)
            .andExpect(status().isForbidden())
            .andExpect(content().string(not(containsString("subscription-read-only"))));
        moveTrial(blocked.orgId(), 10);
        call(GET, "/patients/" + patient + "/treatment-plans", blocked.member(), null).andExpect(status().isForbidden());
    }

    // ---- la cuenta personal ----

    /** Con el token viejo en la cabecera, como lo manda el cliente: entonces sí hay clínica en el contexto. */
    @Test
    void the_session_keeps_working_even_with_the_old_token_in_the_header() throws Exception {
        String email = "login-" + UUID.randomUUID() + "@test.local";
        asOwner("UPDATE users SET email = '" + email + "', password_hash = '" + passwordEncoder.encode("password123")
            + "' WHERE id = " + blocked.memberId());

        var login = call(POST, "/auth/login", blocked.member(), "{\"email\":\"" + email + "\",\"password\":\"password123\"}")
            .andExpect(status().isOk()).andReturn().getResponse();
        String token = JsonPath.read(login.getContentAsString(), "$.accessToken");
        var cookie = login.getCookies()[0];

        var refreshed = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .post("/auth/refresh").header("Authorization", "Bearer " + token).cookie(cookie))
            .andExpect(status().isOk()).andReturn().getResponse();
        assertBlocked(call(POST, "/patients", JsonPath.read(refreshed.getContentAsString(), "$.accessToken"), NEW_PATIENT));

        call(PATCH, "/me/profile", token, "{\"fullName\":\"Nombre Nuevo\"}").andExpect(status().isOk());
        call(POST, "/auth/password", token, "{\"currentPassword\":\"password123\",\"newPassword\":\"password456\"}")
            .andExpect(status().is2xxSuccessful());
        call(POST, "/auth/logout", token, null).andExpect(status().is2xxSuccessful());
        assertThat(passwordEncoder.matches("password456", passwordOf(blocked.memberId()))).isTrue();
    }

    private String passwordOf(long userId) throws Exception {
        try (Connection owner = ownerConnection(); var s = owner.createStatement();
             var rs = s.executeQuery("SELECT password_hash FROM users WHERE id = " + userId)) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    void a_pending_invitation_can_still_be_accepted() throws Exception {
        String email = "tarde-" + UUID.randomUUID() + "@test.local";
        String body = invitedAdminRegisterBody("Clínica Tardía", email, "password123", "Ana Admin");
        asOwner("UPDATE organizations SET trial_ends_on = trial_ends_on - 40 WHERE id = (SELECT organization_id FROM "
            + "invitations WHERE email = '" + email + "')");

        String registered = call(POST, "/auth/register", null, body).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(registered, "$.accessToken");
        call(GET, "/organizations/me/subscription", token, null).andExpect(jsonPath("$.readOnly").value(true));
        assertBlocked(call(POST, "/patients", token, NEW_PATIENT));
    }
}
