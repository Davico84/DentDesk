package com.odontorisas.billing;

import com.jayway.jsonpath.JsonPath;
import com.odontorisas.treatment.TreatmentHttpTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cuenta, pagos, anulaciones y caja por HTTP (add-patient-billing), un test por scenario. Lo que depende del día o de
 * carreras está en {@link PatientAccountServiceIT}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PatientAccountControllerIT extends TreatmentHttpTestBase {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private Clinic clinicA;
    private Clinic clinicB;
    private Member reception;
    private long procedure;

    @BeforeEach
    void twoClinics() throws Exception {
        clinicA = clinic("Clínica A", true);
        clinicB = clinic("Clínica B", true);
        reception = member(clinicA, false);
        procedure = procedure(clinicA, "Resina simple", "R-01", "120.00", true);
    }

    // ---- siembra ----

    /** Tratamiento en la pieza 16, con todo lo clínico cargado para comprobar que no sale. */
    private long treatment(String price, int daysAgo) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, "INSERT INTO treatment (organization_id, patient_id, procedure_id, procedure_name, procedure_code, "
                + "price, performed_on, location_kind, teeth, surfaces, observation, signed_by_user_id, signer_full_name, "
                + "signer_cop_number, signer_licensed_until, registered_at, created_by, updated_by) VALUES ("
                + clinicA.orgId() + ", " + clinicA.patientId() + ", " + procedure + ", 'Resina simple', 'R-01', " + price
                + ", current_date - " + daysAgo + ", 'TOOTH', '{16}', '{M}', 'caries profunda', " + clinicA.adminId()
                + ", 'Dra. Ríos', '54321', current_date, now(), " + clinicA.adminId() + ", " + clinicA.adminId()
                + ") RETURNING id");
        }
    }

    private void annulTreatment(long treatmentId) throws SQLException {
        execute("INSERT INTO treatment_annulment (organization_id, treatment_id, reason, signed_by_user_id, "
            + "signer_full_name, signer_cop_number, signer_licensed_until, annulled_at, created_by, updated_by) VALUES ("
            + clinicA.orgId() + ", " + treatmentId + ", 'pieza equivocada', " + clinicA.adminId() + ", 'Dra. Ríos', "
            + "'54321', current_date, now(), " + clinicA.adminId() + ", " + clinicA.adminId() + ")");
    }

    private void execute(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    // ---- peticiones ----

    private ResultActions account(String bearer, long patientId) throws Exception {
        return mockMvc.perform(get("/patients/" + patientId + "/account").header("Authorization", bearer));
    }

    private static String body(String amount, String method, String reference, UUID requestId) {
        return "{\"amount\":" + amount + ",\"method\":" + (method == null ? "null" : "\"" + method + "\"")
            + ",\"reference\":" + (reference == null ? "null" : "\"" + reference + "\"")
            + ",\"requestId\":\"" + requestId + "\"}";
    }

    private ResultActions pay(String bearer, long patientId, String json) throws Exception {
        return mockMvc.perform(post("/patients/" + patientId + "/payments").header("Authorization", bearer)
            .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions pay(String amount, String method) throws Exception {
        return pay(reception.bearer(), clinicA.patientId(), body(amount, method, null, UUID.randomUUID()));
    }

    private long paid(String amount) throws Exception {
        return idOf(pay(amount, "CASH").andExpect(status().isCreated()).andReturn());
    }

    private ResultActions annul(String bearer, long patientId, long paymentId, String reason) throws Exception {
        return mockMvc.perform(post("/patients/" + patientId + "/payments/" + paymentId + "/annulment")
            .header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
            .content(reason == null ? "{}" : "{\"reason\":\"" + reason + "\"}"));
    }

    private ResultActions cash(String bearer, String date) throws Exception {
        return mockMvc.perform(get("/cash-register" + (date == null ? "" : "?date=" + date))
            .header("Authorization", bearer));
    }

    private void assertBalance(double expected) throws Exception {
        account(reception.bearer(), clinicA.patientId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.balance").value(expected));
    }

    // ---- Cuenta del paciente ----

    @Test
    void a_patient_with_debt_shows_charges_payments_and_balance() throws Exception {
        treatment("120.00", 0);
        treatment("70.00", 0);
        paid("150.00");

        account(reception.bearer(), clinicA.patientId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.charges", hasSize(2)))
            .andExpect(jsonPath("$.payments", hasSize(1)))
            .andExpect(jsonPath("$.balance").value(40.00));
    }

    @Test
    void a_payment_without_treatments_leaves_credit() throws Exception {
        paid("200.00");

        assertBalance(-200.00);
    }

    @Test
    void an_annulled_treatment_stays_marked_and_does_not_count() throws Exception {
        long wrong = treatment("120.00", 1);
        treatment("70.00", 0);
        assertBalance(190.00);

        annulTreatment(wrong);

        account(reception.bearer(), clinicA.patientId())
            .andExpect(jsonPath("$.charges[*].annulled", contains(false, true)))
            .andExpect(jsonPath("$.balance").value(70.00));
    }

    @Test
    void an_accepted_plan_is_not_debt() throws Exception {
        String who = clinicA.adminId() + ", " + clinicA.adminId();
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            owner.setAutoCommit(false);
            long plan = id(s, "INSERT INTO treatment_plan (organization_id, patient_id, created_by, updated_by) VALUES ("
                + clinicA.orgId() + ", " + clinicA.patientId() + ", " + who + ") RETURNING id");
            long block = id(s, "INSERT INTO treatment_plan_block (organization_id, plan_id, number, created_by, updated_by) "
                + "VALUES (" + clinicA.orgId() + ", " + plan + ", 1, " + who + ") RETURNING id");
            s.execute("INSERT INTO treatment_plan_item (organization_id, block_id, procedure_id, procedure_name, price, "
                + "location_kind, position, created_by, updated_by) VALUES (" + clinicA.orgId() + ", " + block + ", "
                + procedure + ", 'Resina simple', 900.00, 'GENERAL', 0, " + who + ")");
            s.execute("UPDATE treatment_plan_block SET status = 'PRESENTADO', presented_at = now(), presented_by = "
                + clinicA.adminId() + " WHERE id = " + block);
            s.execute("UPDATE treatment_plan SET status = 'PRESENTADO' WHERE id = " + plan);
            s.execute("UPDATE treatment_plan_block SET status = 'ACEPTADO', accepted_at = now(), accepted_by = "
                + clinicA.adminId() + ", signer_full_name = 'Dra. Ríos', signer_cop_number = '54321', "
                + "signer_licensed_until = current_date, approved_amount = 900 WHERE id = " + block);
            s.execute("UPDATE treatment_plan SET status = 'ACEPTADO' WHERE id = " + plan);
            owner.commit();
        }

        account(reception.bearer(), clinicA.patientId())
            .andExpect(jsonPath("$.charges", hasSize(0)))
            .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void movements_come_from_the_most_recent_to_the_oldest() throws Exception {
        treatment("10.00", 5);
        treatment("20.00", 0);
        treatment("30.00", 2);
        long first = paid("1.00");
        long second = paid("2.00");

        account(reception.bearer(), clinicA.patientId())
            .andExpect(jsonPath("$.charges[*].price", contains(20.00, 30.00, 10.00)))
            .andExpect(jsonPath("$.payments[*].id", contains((int) second, (int) first)));
    }

    @Test
    void an_account_without_movements_is_empty() throws Exception {
        account(reception.bearer(), clinicA.patientId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.charges", hasSize(0)))
            .andExpect(jsonPath("$.payments", hasSize(0)))
            .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void the_account_of_a_patient_of_another_clinic_does_not_exist() throws Exception {
        account(reception.bearer(), clinicB.patientId()).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("/errors/patient-not-found"));
    }

    @Test
    void without_a_session_nothing_is_returned() throws Exception {
        mockMvc.perform(get("/patients/" + clinicA.patientId() + "/account")).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.balance").doesNotExist());
    }

    // ---- Cargos sin datos clínicos ----

    @Test
    void reception_sees_the_charge_with_exactly_the_administrative_fields() throws Exception {
        annulTreatment(treatment("120.00", 0));

        String json = account(reception.bearer(), clinicA.patientId()).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        Map<String, Object> account = JsonPath.read(json, "$");
        assertThat(account.keySet()).isEqualTo(Set.of("balance", "charges", "payments"));
        List<Map<String, Object>> charges = JsonPath.read(json, "$.charges");
        assertThat(charges).singleElement().satisfies(charge -> {
            assertThat(charge.keySet()).isEqualTo(
                Set.of("performedOn", "procedureName", "procedureCode", "price", "dentistName", "annulled"));
            assertThat(charge).containsEntry("procedureName", "Resina simple").containsEntry("procedureCode", "R-01")
                .containsEntry("dentistName", "Dra. Ríos").containsEntry("annulled", true);
        });
        assertThat(json).doesNotContain("caries profunda", "54321", "pieza equivocada");
    }

    @Test
    void an_enabled_dentist_gets_the_same_charges_as_reception() throws Exception {
        treatment("120.00", 0);
        String expected = account(reception.bearer(), clinicA.patientId()).andReturn().getResponse()
            .getContentAsString(StandardCharsets.UTF_8);

        account(member(clinicA, true).bearer(), clinicA.patientId()).andExpect(status().isOk())
            .andExpect(content().json(expected));
    }

    @Test
    void seeing_the_charges_does_not_open_the_treatments() throws Exception {
        treatment("120.00", 0);

        mockMvc.perform(get("/patients/" + clinicA.patientId() + "/treatments")
                .header("Authorization", reception.bearer()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type").value("/errors/clinical-capacity-required"));
    }

    // ---- Registrar un pago a cuenta ----

    @Test
    void a_partial_payment_is_registered_with_date_author_and_balance() throws Exception {
        treatment("240.00", 0);

        pay(reception.bearer(), clinicA.patientId(), body("200.00", "YAPE", " 8812 ", UUID.randomUUID()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.amount").value(200.00))
            .andExpect(jsonPath("$.method").value("YAPE"))
            .andExpect(jsonPath("$.reference").value("8812"))
            .andExpect(jsonPath("$.paidOn").value(LocalDate.now(LIMA).toString()))
            .andExpect(jsonPath("$.registeredByName").value("Recepción"))
            .andExpect(jsonPath("$.balanceAfter").value(40.00))
            .andExpect(jsonPath("$.annullable").value(true))
            .andExpect(jsonPath("$.annulment").value(nullValue()));
        assertBalance(40.00);
    }

    @Test
    void a_payment_above_the_debt_is_accepted_as_credit() throws Exception {
        treatment("240.00", 0);

        pay("300.00", "CASH").andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(-60.00));
        assertBalance(-60.00);
    }

    @Test
    void an_invalid_amount_is_rejected_pointing_at_it() throws Exception {
        for (String amount : new String[] {"null", "0", "-5", "10.123"}) {
            pay(amount, "CASH").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'amount')]").exists());
        }
        assertBalance(0);
    }

    @Test
    void an_invalid_method_is_rejected_pointing_at_it() throws Exception {
        for (String method : new String[] {null, "CHEQUE"}) {
            pay("10.00", method).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'method')]").exists());
        }
        assertBalance(0);
    }

    @Test
    void a_blank_reference_is_stored_as_none_and_a_long_one_is_rejected() throws Exception {
        for (String reference : new String[] {"", "   "}) {
            pay(reception.bearer(), clinicA.patientId(), body("10.00", "CASH", reference, UUID.randomUUID()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reference").value(nullValue()));
        }
        pay(reception.bearer(), clinicA.patientId(), body("10.00", "CASH", "x".repeat(61), UUID.randomUUID()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[?(@.field == 'reference')]").exists());
    }

    @Test
    void a_date_sent_by_the_client_is_ignored() throws Exception {
        String json = body("10.00", "CASH", null, UUID.randomUUID()).replace("{\"amount\"",
            "{\"paidOn\":\"2020-01-01\",\"amount\"");

        pay(reception.bearer(), clinicA.patientId(), json).andExpect(status().isCreated())
            .andExpect(jsonPath("$.paidOn").value(LocalDate.now(LIMA).toString()));
    }

    @Test
    void an_archived_patient_can_pay() throws Exception {
        treatment("100.00", 0);
        execute("UPDATE patients SET status = 'INACTIVE' WHERE id = " + clinicA.patientId());

        pay("60.00", "CASH").andExpect(status().isCreated());
        assertBalance(40.00);
    }

    @Test
    void a_payment_to_a_patient_of_another_clinic_registers_nothing() throws Exception {
        pay(reception.bearer(), clinicB.patientId(), body("10.00", "CASH", null, UUID.randomUUID()))
            .andExpect(status().isNotFound());

        account(clinicB.bearer(), clinicB.patientId()).andExpect(jsonPath("$.payments", hasSize(0)));
        // Tampoco quedó en la clínica de quien lo intentó.
        account(reception.bearer(), clinicA.patientId()).andExpect(jsonPath("$.payments", hasSize(0)));
        assertBalance(0.00);
    }

    // ---- Un reintento no duplica el pago ----

    @Test
    void resending_the_same_request_returns_the_registered_payment() throws Exception {
        String json = body("50.00", "PLIN", "77", UUID.randomUUID());
        long id = idOf(pay(reception.bearer(), clinicA.patientId(), json).andExpect(status().isCreated()).andReturn());

        pay(reception.bearer(), clinicA.patientId(), json).andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id));
        account(reception.bearer(), clinicA.patientId()).andExpect(jsonPath("$.payments", hasSize(1)));
    }

    @Test
    void the_same_request_id_with_other_data_is_rejected() throws Exception {
        UUID requestId = UUID.randomUUID();
        pay(reception.bearer(), clinicA.patientId(), body("50.00", "CASH", "1", requestId)).andExpect(status().isCreated());
        long other = patient(clinicA, "ACTIVE");

        ResultActions[] attempts = {
            pay(reception.bearer(), clinicA.patientId(), body("51.00", "CASH", "1", requestId)),
            pay(reception.bearer(), clinicA.patientId(), body("50.00", "YAPE", "1", requestId)),
            pay(reception.bearer(), clinicA.patientId(), body("50.00", "CASH", "2", requestId)),
            pay(reception.bearer(), other, body("50.00", "CASH", "1", requestId))};
        for (ResultActions attempt : attempts) {
            attempt.andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/errors/payment-request-reused"));
        }
        account(reception.bearer(), clinicA.patientId()).andExpect(jsonPath("$.payments", hasSize(1)));
        account(reception.bearer(), other).andExpect(jsonPath("$.payments", hasSize(0)));
    }

    @Test
    void two_equal_payments_on_purpose_are_both_registered() throws Exception {
        paid("50.00");
        paid("50.00");

        assertBalance(-100.00);
    }

    // ---- Anular un pago con motivo ----

    @Test
    void whoever_registered_it_annuls_it_the_same_day() throws Exception {
        treatment("100.00", 0);
        long payment = paid("60.00");

        annul(reception.bearer(), clinicA.patientId(), payment, "monto equivocado").andExpect(status().isCreated())
            .andExpect(jsonPath("$.annulment.reason").value("monto equivocado"))
            .andExpect(jsonPath("$.annulment.annulledByName").value("Recepción"))
            .andExpect(jsonPath("$.annulment.annulledAt").exists())
            .andExpect(jsonPath("$.annullable").value(false));
        assertBalance(100.00);
    }

    @Test
    void a_payment_registered_by_someone_else_is_not_annulled_nor_offered() throws Exception {
        long payment = idOf(pay(clinicA.bearer(), clinicA.patientId(), body("60.00", "CASH", null, UUID.randomUUID()))
            .andReturn());

        annul(reception.bearer(), clinicA.patientId(), payment, "motivo").andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type").value("/errors/payment-annulment-forbidden"));
        account(reception.bearer(), clinicA.patientId())
            .andExpect(jsonPath("$.payments[0].annullable").value(false))
            .andExpect(jsonPath("$.payments[0].annulment").value(nullValue()));
        account(clinicA.bearer(), clinicA.patientId()).andExpect(jsonPath("$.payments[0].annullable").value(true));
    }

    @Test
    void a_missing_blank_or_long_reason_is_rejected() throws Exception {
        long payment = paid("60.00");

        for (String reason : new String[] {null, "   ", "x".repeat(501)}) {
            annul(reception.bearer(), clinicA.patientId(), payment, reason).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'reason')]").exists());
        }
        assertBalance(-60.00);
    }

    @Test
    void a_second_annulment_is_rejected() throws Exception {
        long payment = paid("60.00");
        annul(reception.bearer(), clinicA.patientId(), payment, "primera").andExpect(status().isCreated());

        annul(reception.bearer(), clinicA.patientId(), payment, "segunda").andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/payment-already-annulled"));
    }

    @Test
    void a_payment_of_another_patient_or_clinic_does_not_exist() throws Exception {
        long payment = paid("60.00");
        long other = patient(clinicA, "ACTIVE");

        annul(clinicA.bearer(), other, payment, "motivo").andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("/errors/payment-not-found"));
        annul(clinicB.bearer(), clinicB.patientId(), payment, "motivo").andExpect(status().isNotFound());
        annul(clinicB.bearer(), clinicA.patientId(), payment, "motivo").andExpect(status().isNotFound());
        assertBalance(-60.00);
    }

    // ---- Pagos inmutables ----

    @Test
    void the_api_offers_no_way_to_edit_or_delete_a_payment() throws Exception {
        long payment = paid("60.00");

        for (HttpMethod method : new HttpMethod[] {HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE}) {
            int status = mockMvc.perform(request(method, "/patients/" + clinicA.patientId() + "/payments/" + payment)
                .header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus();
            assertThat(status).as(method.name()).isIn(404, 405);
        }
        assertBalance(-60.00);
    }

    // ---- Caja del día ----

    @Test
    void the_cash_register_shows_todays_payments_with_totals_by_method() throws Exception {
        pay("100.00", "CASH");
        pay("50.00", "CASH");
        pay("200.00", "YAPE");

        cash(clinicA.bearer(), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.date").value(LocalDate.now(LIMA).toString()))
            .andExpect(jsonPath("$.payments[*].amount", contains(100.00, 50.00, 200.00)))
            .andExpect(jsonPath("$.payments[0].patientName").value("Paciente"))
            .andExpect(jsonPath("$.payments[0].registeredByName").value("Recepción"))
            .andExpect(jsonPath("$.payments[0].registeredAt").exists())
            .andExpect(jsonPath("$.totalsByMethod[?(@.method == 'CASH')].total", contains(150.00)))
            .andExpect(jsonPath("$.totalsByMethod[?(@.method == 'YAPE')].total", contains(200.00)))
            .andExpect(jsonPath("$.total").value(350.00));
    }

    @Test
    void an_annulled_payment_of_the_day_is_shown_but_not_added() throws Exception {
        paid("100.00");
        annul(reception.bearer(), clinicA.patientId(), paid("40.00"), "duplicado").andExpect(status().isCreated());

        cash(clinicA.bearer(), null)
            .andExpect(jsonPath("$.payments", hasSize(2)))
            .andExpect(jsonPath("$.payments[1].annulment.reason").value("duplicado"))
            .andExpect(jsonPath("$.payments[1].annulment.annulledByName").value("Recepción"))
            .andExpect(jsonPath("$.previousDayAnnulments", hasSize(0)))
            .andExpect(jsonPath("$.total").value(100.00));
    }

    @Test
    void a_day_without_payments_is_empty_and_a_future_one_is_rejected() throws Exception {
        cash(clinicA.bearer(), "2020-01-01").andExpect(status().isOk())
            .andExpect(jsonPath("$.payments", hasSize(0)))
            .andExpect(jsonPath("$.totalsByMethod", hasSize(0)))
            .andExpect(jsonPath("$.total").value(0));

        cash(clinicA.bearer(), LocalDate.now(LIMA).plusDays(1).toString()).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[?(@.field == 'date')]").exists());
    }

    @Test
    void a_member_cannot_see_the_cash_register() throws Exception {
        cash(reception.bearer(), null).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.payments").doesNotExist());
    }

    @Test
    void the_payments_of_another_clinic_are_not_in_the_register() throws Exception {
        paid("100.00");

        cash(clinicB.bearer(), null).andExpect(jsonPath("$.payments", hasSize(0))).andExpect(jsonPath("$.total").value(0));
    }
}
