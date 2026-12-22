package com.odontorisas.treatment;

import com.odontorisas.ClinicalSignerFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenarios de tratamientos realizados a nivel HTTP, contra PostgreSQL real (add-treatments tareas 3.3–3.6): registrar,
 * precio copiado, firma, enlace con la nota, anular y la puerta de lectura clínica.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TreatmentControllerIT extends TreatmentHttpTestBase {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private Clinic clinicA;
    private Clinic clinicB;
    private long filling;

    @BeforeEach
    void twoClinicsWithSealedHistories() throws Exception {
        clinicA = clinic("Clínica A", true);
        clinicB = clinic("Clínica B", true);
        history(clinicA, clinicA.patientId(), true);
        history(clinicB, clinicB.patientId(), true);
        filling = procedure(clinicA, "Obturación simple", "D2140", "80.00", true);
    }

    private static String today() {
        return LocalDate.now(LIMA).toString();
    }

    private static String body(long procedureId, String performedOn, String location, String extra) {
        return "{\"procedureId\":" + procedureId + ",\"performedOn\":\"" + performedOn + "\",\"location\":" + location
            + (extra.isEmpty() ? "" : "," + extra) + "}";
    }

    private static final String GENERAL = "{\"kind\":\"GENERAL\"}";
    private static final String TOOTH_16_MO = "{\"kind\":\"TOOTH\",\"teeth\":[16],\"surfaces\":[\"MESIAL\",\"OCLUSAL\"]}";

    private String treatments(Clinic clinic, long patientId) {
        return "/patients/" + patientId + "/treatments";
    }

    private ResultActions register(String bearer, long patientId, String json) throws Exception {
        return mockMvc.perform(post("/patients/" + patientId + "/treatments").header("Authorization", bearer)
            .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long registered(Clinic clinic, String json) throws Exception {
        return idOf(register(clinic.bearer(), clinic.patientId(), json).andExpect(status().isCreated()).andReturn());
    }

    private ResultActions annul(String bearer, long patientId, long treatmentId, String reason) throws Exception {
        return mockMvc.perform(post("/patients/" + patientId + "/treatments/" + treatmentId + "/annulment")
            .header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
            .content(reason == null ? "{}" : "{\"reason\":\"" + reason + "\"}"));
    }

    private int treatmentsIn(long orgId) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT count(*) FROM treatment WHERE organization_id = " + orgId)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void ownerExecute(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    // --- Registrar un tratamiento realizado ---

    @Test
    void a_treatment_is_registered_on_a_patient_with_a_sealed_history() throws Exception {
        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, ""))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("REGISTRADO"))
            .andExpect(jsonPath("$.performedOn").value(today()))
            .andExpect(jsonPath("$.registeredAt").exists())
            .andExpect(jsonPath("$.annulment").value(nullValue()));
    }

    @Test
    void a_history_in_draft_or_missing_blocks_the_registration() throws Exception {
        long draft = patient(clinicA, "ACTIVE");
        history(clinicA, draft, false);
        long none = patient(clinicA, "ACTIVE");

        for (long patientId : new long[] {draft, none}) {
            register(clinicA.bearer(), patientId, body(filling, today(), GENERAL, ""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/errors/clinical-history-not-completed"));
        }
        assertThat(treatmentsIn(clinicA.orgId())).isZero();
    }

    @Test
    void an_archived_patient_is_rejected() throws Exception {
        long archived = patient(clinicA, "INACTIVE");
        history(clinicA, archived, true);

        register(clinicA.bearer(), archived, body(filling, today(), GENERAL, ""))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/patient-inactive"));
    }

    @Test
    void a_patient_of_another_clinic_does_not_exist() throws Exception {
        register(clinicA.bearer(), clinicB.patientId(), body(filling, today(), GENERAL, ""))
            .andExpect(status().isNotFound());
        assertThat(treatmentsIn(clinicA.orgId()) + treatmentsIn(clinicB.orgId())).isZero();
    }

    @Test
    void an_inactive_missing_or_foreign_procedure_is_rejected() throws Exception {
        long inactive = procedure(clinicA, "Blanqueamiento", null, "300", false);
        long ofB = procedure(clinicB, "Profilaxis", null, "50", true);

        register(clinicA.bearer(), clinicA.patientId(), body(inactive, today(), GENERAL, ""))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/procedure-inactive"));
        for (long procedureId : new long[] {ofB, 999_999L}) {
            register(clinicA.bearer(), clinicA.patientId(), body(procedureId, today(), GENERAL, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("procedureId"));
        }
    }

    @Test
    void missing_required_fields_are_named() throws Exception {
        register(clinicA.bearer(), clinicA.patientId(), "{}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[?(@.field == 'procedureId')]").exists())
            .andExpect(jsonPath("$.errors[?(@.field == 'performedOn')]").exists())
            .andExpect(jsonPath("$.errors[?(@.field == 'location')]").exists());
    }

    @Test
    void a_future_date_in_the_clinic_zone_is_rejected() throws Exception {
        // La clínica en una zona distinta de la JVM y de Lima: "hoy" es el de la clínica.
        ownerExecute("UPDATE organization_settings SET timezone = 'Pacific/Kiritimati' WHERE organization_id = "
            + clinicA.orgId());
        LocalDate clinicToday = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));

        register(clinicA.bearer(), clinicA.patientId(), body(filling, clinicToday.plusDays(1).toString(), GENERAL, ""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("performedOn"));
        register(clinicA.bearer(), clinicA.patientId(), body(filling, clinicToday.toString(), GENERAL, ""))
            .andExpect(status().isCreated());
    }

    @Test
    void a_past_treatment_keeps_its_date_and_the_real_registration_time() throws Exception {
        String lastYear = LocalDate.now(LIMA).minusYears(1).toString();

        register(clinicA.bearer(), clinicA.patientId(), body(filling, lastYear, GENERAL, ""))
            .andExpect(jsonPath("$.performedOn").value(lastYear))
            .andExpect(jsonPath("$.registeredAt").value(org.hamcrest.Matchers.startsWith(
                java.time.Instant.now().toString().substring(0, 10))));
    }

    // --- Precio copiado al registrar ---

    @Test
    void the_price_name_and_code_are_copied_from_the_price_list() throws Exception {
        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, ""))
            .andExpect(jsonPath("$.price").value(80.00))
            .andExpect(jsonPath("$.procedureName").value("Obturación simple"))
            .andExpect(jsonPath("$.procedureCode").value("D2140"));
    }

    @Test
    void the_price_can_be_adjusted_or_zero_and_the_price_list_does_not_change() throws Exception {
        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, "\"price\":60.00"))
            .andExpect(jsonPath("$.price").value(60.00));
        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, "\"price\":0"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.price").value(0));

        mockMvc.perform(get("/procedures/" + filling).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.price").value(80.00));
    }

    @Test
    void a_later_price_list_change_does_not_alter_registered_treatments() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));

        mockMvc.perform(put("/procedures/" + filling).header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Obturación resina\",\"code\":\"D2330\",\"price\":90.00}"))
            .andExpect(status().isOk());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "/" + id).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.price").value(80.00))
            .andExpect(jsonPath("$.procedureName").value("Obturación simple"))
            .andExpect(jsonPath("$.procedureCode").value("D2140"));
    }

    @Test
    void an_invalid_amount_is_rejected() throws Exception {
        for (String price : new String[] {"-1", "10.555"}) {
            register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, "\"price\":" + price))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("price"));
        }
    }

    // --- Ubicación (lo que el HTTP agrega a TreatmentLocationTest) ---

    @Test
    void the_location_is_persisted_and_an_incoherent_one_is_rejected() throws Exception {
        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), TOOTH_16_MO, ""))
            .andExpect(jsonPath("$.locationKind").value("TOOTH"))
            .andExpect(jsonPath("$.teeth[0]").value(16))
            .andExpect(jsonPath("$.surfaces[0]").value("MESIAL"))
            .andExpect(jsonPath("$.surfaces[1]").value("OCLUSAL"));
        register(clinicA.bearer(), clinicA.patientId(),
                body(filling, today(), "{\"kind\":\"TOOTH_RANGE\",\"teeth\":[14,15,16]}", ""))
            .andExpect(jsonPath("$.teeth.length()").value(3))
            .andExpect(jsonPath("$.teeth[2]").value(16));

        register(clinicA.bearer(), clinicA.patientId(),
                body(filling, today(), "{\"kind\":\"TOOTH\",\"teeth\":[11],\"surfaces\":[\"OCLUSAL\"]}", ""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("location.surfaces"));
    }

    // --- Firma ---

    @Test
    void the_treatment_keeps_the_signer_credential_even_after_a_renewal() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));
        String copAtSigning;
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT signer_cop_number, signer_licensed_until FROM treatment WHERE id = " + id)) {
            rs.next();
            copAtSigning = rs.getString(1);
            assertThat(rs.getDate(2).toLocalDate()).isAfter(LocalDate.now(LIMA));
        }

        ownerExecute("UPDATE professional_credential SET licensed_until = current_date + 900 WHERE user_id = "
            + clinicA.adminId());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "/" + id).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.signer.fullName").value("Dra. Admin"))
            .andExpect(jsonPath("$.signer.copNumber").value(copAtSigning))
            .andExpect(jsonPath("$.signer.licensedUntil").value(LocalDate.now(LIMA).plusDays(365).toString()))
            .andExpect(jsonPath("$.signedByUserId").value(clinicA.adminId()));
    }

    @Test
    void without_clinical_capacity_nothing_is_registered_or_annulled() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));
        Member noCredential = member(clinicA, false);
        Member expired = member(clinicA, true);
        ownerExecute("UPDATE professional_credential SET licensed_until = " + ClinicalSignerFixtures.TODAY_IN_PERU_SQL
            + " - 1 WHERE user_id = "
            + expired.userId());
        Member revoked = member(clinicA, true);
        ownerExecute("SELECT set_config('app.user_id', '" + clinicA.adminId() + "', false); UPDATE memberships SET clinical_capacity_revoked_at = now(), clinical_capacity_revoked_by = "
            + clinicA.adminId() + " WHERE user_id = " + revoked.userId());

        String[][] cases = {{noCredential.bearer(), "NO_CREDENTIAL"}, {expired.bearer(), "EXPIRED"},
            {revoked.bearer(), "REVOKED"}};
        for (String[] c : cases) {
            register(c[0], clinicA.patientId(), body(filling, today(), GENERAL, ""))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("/errors/clinical-capacity-required"))
                .andExpect(jsonPath("$.reason").value(c[1]));
            annul(c[0], clinicA.patientId(), id, "motivo")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value(c[1]));
        }
        assertThat(treatmentsIn(clinicA.orgId())).isEqualTo(1);
    }

    // --- Enlace con la nota de consulta ---

    @Test
    void a_treatment_links_to_an_open_or_sealed_note_without_changing_it() throws Exception {
        long open = note(clinicA, clinicA.patientId());

        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, "\"consultationNoteId\":" + open))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.consultationNoteId").value(open));

        ownerExecute("UPDATE consultation_note SET reason = 'Dolor', examination = 'Caries', treatment = 'Obturación', "
            + "status = 'SELLADA', sealed_at = now(), sealed_by = " + clinicA.adminId() + ", signer_full_name = 'Dra. "
            + "Prueba', signer_cop_number = '12345', signer_licensed_until = current_date WHERE id = " + open);
        String sealedBefore = noteRow(open);

        register(clinicA.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, "\"consultationNoteId\":" + open))
            .andExpect(status().isCreated());
        assertThat(noteRow(open)).isEqualTo(sealedBefore);
    }

    private String noteRow(long noteId) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT row_to_json(n)::text FROM consultation_note n WHERE id = " + noteId)) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    void a_note_of_another_patient_missing_or_of_another_clinic_is_rejected() throws Exception {
        long otherPatient = patient(clinicA, "ACTIVE");
        long noteOfOther = note(clinicA, otherPatient);
        long noteOfB = note(clinicB, clinicB.patientId());

        for (long noteId : new long[] {noteOfOther, noteOfB, 999_999L}) {
            register(clinicA.bearer(), clinicA.patientId(),
                    body(filling, today(), GENERAL, "\"consultationNoteId\":" + noteId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("consultationNoteId"));
        }
        assertThat(treatmentsIn(clinicA.orgId())).isZero();
    }

    @Test
    void the_treatments_of_a_note_include_the_annulled_ones() throws Exception {
        long noteId = note(clinicA, clinicA.patientId());
        long linked = registered(clinicA, body(filling, today(), GENERAL, "\"consultationNoteId\":" + noteId));
        registered(clinicA, body(filling, today(), GENERAL, ""));
        annul(clinicA.bearer(), clinicA.patientId(), linked, "pieza equivocada").andExpect(status().isCreated());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "?consultationNoteId=" + noteId)
                .header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].id").value(linked))
            .andExpect(jsonPath("$.items[0].status").value("ANULADO"));
    }

    @Test
    void a_note_with_linked_treatments_cannot_be_discarded_even_if_annulled() throws Exception {
        // clinical-history, "Rechazar el descarte de una nota con tratamientos enlazados" (delta de add-treatments).
        long noteId = note(clinicA, clinicA.patientId());
        long linked = registered(clinicA, body(filling, today(), GENERAL, "\"consultationNoteId\":" + noteId));
        annul(clinicA.bearer(), clinicA.patientId(), linked, "pieza equivocada").andExpect(status().isCreated());

        mockMvc.perform(delete("/patients/" + clinicA.patientId() + "/consultation-notes/" + noteId)
                .header("Authorization", clinicA.bearer()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/consultation-note-not-empty"));
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "/" + linked).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.consultationNoteId").value(noteId));
    }

    @Test
    void deactivating_and_reactivating_a_procedure_does_not_change_registered_treatments() throws Exception {
        // treatments, "Desactivar y reactivar": los tratamientos ya registrados no cambian.
        long id = registered(clinicA, body(filling, today(), TOOTH_16_MO, ""));
        String url = treatments(clinicA, clinicA.patientId()) + "/" + id;

        mockMvc.perform(post("/procedures/" + filling + "/deactivate").header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk());
        mockMvc.perform(get(url).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.status").value("REGISTRADO"))
            .andExpect(jsonPath("$.procedureName").value("Obturación simple"))
            .andExpect(jsonPath("$.procedureCode").value("D2140"))
            .andExpect(jsonPath("$.price").value(80.00))
            .andExpect(jsonPath("$.teeth[0]").value(16));
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.totalRegistered").value(80.00));

        mockMvc.perform(post("/procedures/" + filling + "/reactivate").header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk());
        mockMvc.perform(get(url).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.procedureName").value("Obturación simple"))
            .andExpect(jsonPath("$.price").value(80.00));
    }

    // --- Anular ---

    @Test
    void the_author_annuls_with_a_reason_and_the_data_stays_visible() throws Exception {
        long id = registered(clinicA, body(filling, today(), TOOTH_16_MO, ""));

        annul(clinicA.bearer(), clinicA.patientId(), id, "pieza equivocada")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ANULADO"))
            .andExpect(jsonPath("$.annulment.reason").value("pieza equivocada"))
            .andExpect(jsonPath("$.annulment.signedByUserId").value(clinicA.adminId()))
            .andExpect(jsonPath("$.annulment.annulledAt").exists())
            .andExpect(jsonPath("$.teeth[0]").value(16))
            .andExpect(jsonPath("$.price").value(80.00));
    }

    @Test
    void a_missing_or_blank_reason_is_rejected() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));

        for (String reason : new String[] {null, "   "}) {
            annul(clinicA.bearer(), clinicA.patientId(), id, reason)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
        }
    }

    @Test
    void another_user_cannot_annul_even_an_admin_with_capacity() throws Exception {
        Member author = member(clinicA, true);
        long id = idOf(register(author.bearer(), clinicA.patientId(), body(filling, today(), GENERAL, ""))
            .andExpect(status().isCreated()).andReturn());

        annul(clinicA.bearer(), clinicA.patientId(), id, "no corresponde")
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type").value("/errors/treatment-not-author"));
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "/" + id).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.status").value("REGISTRADO"));
    }

    @Test
    void a_treatment_is_annulled_at_most_once() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));
        annul(clinicA.bearer(), clinicA.patientId(), id, "primera").andExpect(status().isCreated());

        annul(clinicA.bearer(), clinicA.patientId(), id, "segunda")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-already-annulled"));
    }

    @Test
    void a_mistake_is_corrected_by_annulling_and_registering_again() throws Exception {
        long wrong = registered(clinicA, body(filling, today(), "{\"kind\":\"TOOTH\",\"teeth\":[26]}", ""));
        annul(clinicA.bearer(), clinicA.patientId(), wrong, "pieza equivocada").andExpect(status().isCreated());
        registered(clinicA, body(filling, today(), "{\"kind\":\"TOOTH\",\"teeth\":[16]}", ""));

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.items.length()").value(2))
            .andExpect(jsonPath("$.totalRegistered").value(80.00));
    }

    // --- Inmutables también por la API ---

    @Test
    void the_api_offers_no_way_to_edit_or_delete_a_treatment() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));
        String url = treatments(clinicA, clinicA.patientId()) + "/" + id;

        mockMvc.perform(put(url).header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(body(filling, today(), GENERAL, "\"price\":1")))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(patch(url).header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"price\":1}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete(url).header("Authorization", clinicA.bearer()))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get(url).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.price").value(80.00));
    }

    // --- Lectura solo con capacidad clínica ---

    @Test
    void the_list_is_newest_first_with_annulled_ones_out_of_the_total() throws Exception {
        String lastMonth = LocalDate.now(LIMA).minusMonths(1).toString();
        long old = registered(clinicA, body(filling, lastMonth, GENERAL, "\"price\":50"));
        long recent = registered(clinicA, body(filling, today(), GENERAL, ""));
        long annulled = registered(clinicA, body(filling, today(), GENERAL, "\"price\":30"));
        annul(clinicA.bearer(), clinicA.patientId(), annulled, "duplicado").andExpect(status().isCreated());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(3))
            .andExpect(jsonPath("$.items[0].id").value(annulled))
            .andExpect(jsonPath("$.items[0].status").value("ANULADO"))
            .andExpect(jsonPath("$.items[0].annulment.reason").value("duplicado"))
            .andExpect(jsonPath("$.items[1].id").value(recent))
            .andExpect(jsonPath("$.items[2].id").value(old))
            .andExpect(jsonPath("$.totalRegistered").value(130.00))
            .andExpect(jsonPath("$.enabledForTreatment").value(true));
    }

    @Test
    void a_patient_without_treatments_gives_an_empty_list() throws Exception {
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(0))
            .andExpect(jsonPath("$.totalRegistered").value(0));
    }

    @Test
    void without_clinical_capacity_reading_is_denied_without_any_treatment() throws Exception {
        long id = registered(clinicA, body(filling, today(), GENERAL, ""));
        long noteId = note(clinicA, clinicA.patientId());
        Member member = member(clinicA, false);
        Clinic adminWithoutCapacity = clinic("Clínica sin credencial", false);
        history(adminWithoutCapacity, adminWithoutCapacity.patientId(), true);

        for (String url : new String[] {treatments(clinicA, clinicA.patientId()),
            treatments(clinicA, clinicA.patientId()) + "/" + id,
            treatments(clinicA, clinicA.patientId()) + "?consultationNoteId=" + noteId}) {
            mockMvc.perform(get(url).header("Authorization", member.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("/errors/clinical-capacity-required"))
                .andExpect(jsonPath("$.reason").value("NO_CREDENTIAL"))
                .andExpect(jsonPath("$.items").doesNotExist());
        }
        mockMvc.perform(get(treatments(adminWithoutCapacity, adminWithoutCapacity.patientId()))
                .header("Authorization", adminWithoutCapacity.bearer()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.reason").value("NO_CREDENTIAL"));
    }

    @Test
    void expired_or_revoked_capacity_denies_reading_with_its_reason() throws Exception {
        Member expired = member(clinicA, true);
        ownerExecute("UPDATE professional_credential SET licensed_until = " + ClinicalSignerFixtures.TODAY_IN_PERU_SQL
            + " - 1 WHERE user_id = "
            + expired.userId());
        Member revoked = member(clinicA, true);
        ownerExecute("SELECT set_config('app.user_id', '" + clinicA.adminId() + "', false); UPDATE memberships SET clinical_capacity_revoked_at = now(), clinical_capacity_revoked_by = "
            + clinicA.adminId() + " WHERE user_id = " + revoked.userId());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", expired.bearer()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.reason").value("EXPIRED"))
            .andExpect(jsonPath("$.expiredOn").exists());
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", revoked.bearer()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.reason").value("REVOKED"));
    }

    @Test
    void a_treatment_of_another_clinic_does_not_exist() throws Exception {
        long procedureB = procedure(clinicB, "Profilaxis", null, "50", true);
        long ofB = registered(clinicB, body(procedureB, today(), GENERAL, ""));

        mockMvc.perform(get(treatments(clinicA, clinicB.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get(treatments(clinicA, clinicB.patientId()) + "/" + ofB).header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()) + "/" + ofB).header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("/errors/treatment-not-found"));
    }

    // --- Sesión ---

    @Test
    void without_a_session_treatments_are_unauthorized() throws Exception {
        mockMvc.perform(get(treatments(clinicA, clinicA.patientId()))).andExpect(status().isUnauthorized());
    }

    @Test
    void an_inactive_membership_is_rejected() throws Exception {
        Member member = member(clinicA, true);
        ownerExecute("SELECT set_config('app.user_id', '" + clinicA.adminId() + "', false); UPDATE memberships SET status = 'INACTIVE' WHERE user_id = " + member.userId());

        mockMvc.perform(get(treatments(clinicA, clinicA.patientId())).header("Authorization", member.bearer()))
            .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }
}
