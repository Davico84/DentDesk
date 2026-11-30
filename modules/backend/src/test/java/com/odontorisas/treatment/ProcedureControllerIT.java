package com.odontorisas.treatment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenarios de "Tarifario de procedimientos administrado por el ADMIN" y "Consulta del tarifario para el personal"
 * a nivel HTTP, contra PostgreSQL real (add-treatments tareas 2.1 y 2.2).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProcedureControllerIT extends TreatmentHttpTestBase {

    private Clinic clinicA;
    private Clinic clinicB;

    @BeforeEach
    void twoClinics() throws Exception {
        clinicA = clinic("Clínica A", false);
        clinicB = clinic("Clínica B", false);
    }

    private static String body(String name, String code, String price) {
        return "{\"name\":" + json(name) + ",\"code\":" + json(code) + ",\"price\":" + price + "}";
    }

    private static String json(String text) {
        return text == null ? "null" : "\"" + text + "\"";
    }

    private long create(Clinic clinic, String name, String code, String price) throws Exception {
        return idOf(mockMvc.perform(post("/procedures").header("Authorization", clinic.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body(name, code, price)))
            .andExpect(status().isCreated())
            .andReturn());
    }

    // --- Tarifario administrado por el ADMIN ---

    @Test
    void the_admin_creates_an_active_procedure() throws Exception {
        mockMvc.perform(post("/procedures").header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("Obturación simple", "D2140", "80.00")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Obturación simple"))
            .andExpect(jsonPath("$.code").value("D2140"))
            .andExpect(jsonPath("$.price").value(80.00))
            .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void a_blank_code_is_saved_as_no_code_and_two_of_them_do_not_collide() throws Exception {
        long first = create(clinicA, "Profilaxis", "", "50");
        create(clinicA, "Fluorización", "   ", "40");

        mockMvc.perform(get("/procedures/" + first).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.code").doesNotExist());
    }

    @Test
    void the_admin_edits_a_procedure() throws Exception {
        long id = create(clinicA, "Obturación simple", "D2140", "80.00");

        mockMvc.perform(put("/procedures/" + id).header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("Obturación compuesta", "D2150", "95.50")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Obturación compuesta"))
            .andExpect(jsonPath("$.code").value("D2150"))
            .andExpect(jsonPath("$.price").value(95.50));
    }

    @Test
    void a_member_cannot_write_the_price_list() throws Exception {
        long id = create(clinicA, "Obturación simple", "D2140", "80.00");
        Member member = member(clinicA, true);

        mockMvc.perform(post("/procedures").header("Authorization", member.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("Otro", null, "10")))
            .andExpect(status().isForbidden());
        mockMvc.perform(put("/procedures/" + id).header("Authorization", member.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("Otro", null, "10")))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/procedures/" + id + "/deactivate").header("Authorization", member.bearer()))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/procedures/" + id + "/reactivate").header("Authorization", member.bearer()))
            .andExpect(status().isForbidden());

        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT count(*), bool_and(name = 'Obturación simple' AND active) "
                 + "FROM treatment_procedure WHERE organization_id = " + clinicA.orgId())) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(1);
            assertThat(rs.getBoolean(2)).isTrue();
        }
    }

    @Test
    void a_repeated_name_is_rejected_ignoring_case_on_create_and_rename() throws Exception {
        create(clinicA, "Obturación simple", null, "80");
        long other = create(clinicA, "Profilaxis", null, "50");

        mockMvc.perform(post("/procedures").header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("obturación SIMPLE", null, "70")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/procedure-name-taken"));
        mockMvc.perform(put("/procedures/" + other).header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("OBTURACIÓN SIMPLE", null, "50")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/procedure-name-taken"));
    }

    @Test
    void a_repeated_code_is_rejected_ignoring_case() throws Exception {
        create(clinicA, "Obturación simple", "D2140", "80");

        mockMvc.perform(post("/procedures").header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("Otra", "d2140", "70")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/procedure-code-taken"));
    }

    @Test
    void the_same_name_and_code_are_fine_in_another_clinic() throws Exception {
        create(clinicA, "Obturación simple", "D2140", "80");

        create(clinicB, "Obturación simple", "D2140", "90");
    }

    @Test
    void invalid_data_is_rejected_naming_the_field() throws Exception {
        for (String bad : new String[] {
            body("", null, "10"), body(null, null, "10"), body("Sin precio", null, "null"),
            body("Negativo", null, "-1"), body("Tres decimales", null, "10.555")}) {
            mockMvc.perform(post("/procedures").header("Authorization", clinicA.bearer())
                    .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").exists());
        }
    }

    @Test
    void a_deactivated_procedure_leaves_the_active_list_and_comes_back() throws Exception {
        long id = create(clinicA, "Obturación simple", null, "80");

        mockMvc.perform(post("/procedures/" + id + "/deactivate").header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/procedures?activeOnly=true").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/procedures").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/procedures/" + id + "/reactivate").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.active").value(true));
        mockMvc.perform(get("/procedures?activeOnly=true").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(1));
    }

    // --- Consulta para el personal ---

    @Test
    void a_member_without_clinical_capacity_lists_the_active_procedures() throws Exception {
        create(clinicA, "Obturación simple", "D2140", "80");
        long inactive = create(clinicA, "Blanqueamiento", null, "300");
        mockMvc.perform(post("/procedures/" + inactive + "/deactivate").header("Authorization", clinicA.bearer()));
        Member member = member(clinicA, false);

        mockMvc.perform(get("/procedures?activeOnly=true").header("Authorization", member.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("Obturación simple"))
            .andExpect(jsonPath("$[0].code").value("D2140"))
            .andExpect(jsonPath("$[0].price").value(80));
    }

    @Test
    void the_search_matches_name_or_code_ignoring_case() throws Exception {
        create(clinicA, "Obturación simple", "D2140", "80");
        create(clinicA, "Profilaxis", "D1110", "50");
        create(clinicA, "Corona 100%", null, "500");

        mockMvc.perform(get("/procedures?q=d21").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].code").value("D2140"));
        mockMvc.perform(get("/procedures?q=PROFI").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/procedures?q=100%").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("Corona 100%"));
    }

    @Test
    void a_procedure_of_another_clinic_does_not_exist() throws Exception {
        long ofB = create(clinicB, "Obturación simple", null, "80");

        mockMvc.perform(get("/procedures/" + ofB).header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("/errors/procedure-not-found"));
        mockMvc.perform(put("/procedures/" + ofB).header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body("X", null, "1")))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/procedures").header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void without_a_session_the_price_list_is_unauthorized() throws Exception {
        mockMvc.perform(get("/procedures")).andExpect(status().isUnauthorized());
    }
}
