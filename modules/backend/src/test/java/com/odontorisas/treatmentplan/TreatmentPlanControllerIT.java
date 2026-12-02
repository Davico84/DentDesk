package com.odontorisas.treatmentplan;

import com.jayway.jsonpath.JsonPath;
import com.odontorisas.treatment.TreatmentHttpTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenarios de treatment-plans y del requirement agregado a treatments ("Tratamiento realizado desde un ítem del
 * plan") a nivel HTTP, contra PostgreSQL real (add-treatment-plans tareas 2.3–2.6 y 3.1).
 */
@SpringBootTest
@AutoConfigureMockMvc
class TreatmentPlanControllerIT extends TreatmentHttpTestBase {

    private static final String GENERAL = "{\"kind\":\"GENERAL\"}";
    private static final String TOOTH_16_MO = "{\"kind\":\"TOOTH\",\"teeth\":[16],\"surfaces\":[\"MESIAL\",\"OCLUSAL\"]}";

    private Clinic clinicA;
    private Clinic clinicB;
    private long filling;
    private long prophylaxis;

    @BeforeEach
    void clinics() throws Exception {
        clinicA = clinic("Clínica A", true);
        clinicB = clinic("Clínica B", true);
        history(clinicA, clinicA.patientId(), true);
        history(clinicB, clinicB.patientId(), true);
        filling = procedure(clinicA, "Obturación simple", "D2140", "80.00", true);
        prophylaxis = procedure(clinicA, "Profilaxis", null, "50.00", true);
    }

    private String plans(long patientId) {
        return "/patients/" + patientId + "/treatment-plans";
    }

    private ResultActions createPlan(String bearer, long patientId, String body) throws Exception {
        return mockMvc.perform(post(plans(patientId)).header("Authorization", bearer)
            .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long newPlan(Clinic clinic) throws Exception {
        return idOf(createPlan(clinic.bearer(), clinic.patientId(), "{}").andExpect(status().isCreated()).andReturn());
    }

    private ResultActions addItem(Clinic clinic, long plan, long procedure, String location, String price) throws Exception {
        return mockMvc.perform(post(plans(clinic.patientId()) + "/" + plan + "/items").header("Authorization", clinic.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"procedureId\":" + procedure + ",\"location\":" + location + (price == null ? "" : ",\"price\":" + price)
                + "}"));
    }

    private ResultActions action(Clinic clinic, long plan, String action, String body) throws Exception {
        var request = post(plans(clinic.patientId()) + "/" + plan + "/" + action).header("Authorization", clinic.bearer());
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private static long itemId(MvcResult result, int index) throws Exception {
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8),
            "$.blocks[0].items[" + index + "].id")).longValue();
    }

    /** Plan aceptado con obturación 16 MO (70.00) y profilaxis (50.00); devuelve {plan, ítemObturación, ítemProfilaxis}. */
    private long[] acceptedPlan() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, TOOTH_16_MO, "70.00").andExpect(status().isCreated());
        MvcResult last = addItem(clinicA, plan, prophylaxis, GENERAL, null).andExpect(status().isCreated()).andReturn();
        action(clinicA, plan, "present", null).andExpect(status().isOk());
        action(clinicA, plan, "accept", null).andExpect(status().isOk());
        return new long[] {plan, itemId(last, 0), itemId(last, 1)};
    }

    private ResultActions realize(String bearer, long patientId, long procedure, long item, String location, String price)
            throws Exception {
        return mockMvc.perform(post("/patients/" + patientId + "/treatments").header("Authorization", bearer)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"procedureId\":" + procedure + ",\"performedOn\":\"" + LocalDate.now(ZoneId.of("America/Lima"))
                + "\",\"location\":" + location + (price == null ? "" : ",\"price\":" + price) + ",\"planItemId\":" + item
                + "}"));
    }

    private void ownerExecute(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    // --- Crear el plan del paciente ---

    @Test
    void a_plan_is_created_in_draft_with_an_empty_original_budget() throws Exception {
        createPlan(clinicA.bearer(), clinicA.patientId(), "{}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("BORRADOR"))
            .andExpect(jsonPath("$.blocks.length()").value(1))
            .andExpect(jsonPath("$.blocks[0].number").value(1))
            .andExpect(jsonPath("$.blocks[0].items.length()").value(0))
            .andExpect(jsonPath("$.approvedAmount").value(nullValue()));
    }

    @Test
    void a_history_not_sealed_blocks_the_plan() throws Exception {
        long draft = patient(clinicA, "ACTIVE");
        history(clinicA, draft, false);
        long none = patient(clinicA, "ACTIVE");

        for (long patientId : new long[] {draft, none}) {
            createPlan(clinicA.bearer(), patientId, "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/errors/clinical-history-not-completed"));
        }
    }

    @Test
    void an_inactive_patient_or_one_of_another_clinic_is_rejected() throws Exception {
        long inactive = patient(clinicA, "INACTIVE");
        history(clinicA, inactive, true);

        createPlan(clinicA.bearer(), inactive, "{}")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/patient-inactive"));
        createPlan(clinicA.bearer(), clinicB.patientId(), "{}").andExpect(status().isNotFound());
    }

    @Test
    void a_second_live_plan_is_rejected_naming_the_current_one() throws Exception {
        long plan = newPlan(clinicA);

        createPlan(clinicA.bearer(), clinicA.patientId(), "{}")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-already-live"))
            .andExpect(jsonPath("$.currentPlanId").value(plan));
    }

    @Test
    void a_new_plan_after_closing_the_previous_keeps_the_history() throws Exception {
        long first = newPlan(clinicA);
        action(clinicA, first, "annul", null).andExpect(status().isOk());

        long second = newPlan(clinicA);
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.id").value(second))
            .andExpect(jsonPath("$.history.length()").value(1))
            .andExpect(jsonPath("$.history[0].id").value(first))
            .andExpect(jsonPath("$.history[0].status").value("ANULADO"));
    }

    // --- Ítems del presupuesto en borrador ---

    @Test
    void an_item_copies_the_price_list_and_the_total_adds_it() throws Exception {
        long plan = newPlan(clinicA);

        addItem(clinicA, plan, filling, TOOTH_16_MO, null)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.blocks[0].items[0].procedureName").value("Obturación simple"))
            .andExpect(jsonPath("$.blocks[0].items[0].procedureCode").value("D2140"))
            .andExpect(jsonPath("$.blocks[0].items[0].price").value(80.00))
            .andExpect(jsonPath("$.blocks[0].items[0].teeth[0]").value(16))
            .andExpect(jsonPath("$.blocks[0].items[0].progress").value(nullValue()))
            .andExpect(jsonPath("$.blocks[0].total").value(80.00));
    }

    @Test
    void the_price_is_adjusted_and_the_total_recalculated_without_touching_the_price_list() throws Exception {
        long plan = newPlan(clinicA);
        long item = itemId(addItem(clinicA, plan, filling, TOOTH_16_MO, null).andReturn(), 0);

        mockMvc.perform(put(plans(clinicA.patientId()) + "/" + plan + "/items/" + item).header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"procedureId\":" + filling + ",\"location\":" + TOOTH_16_MO + ",\"price\":70.00}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.blocks[0].items[0].price").value(70.00))
            .andExpect(jsonPath("$.blocks[0].total").value(70.00));
        mockMvc.perform(get("/procedures/" + filling).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.price").value(80.00));
    }

    @Test
    void an_invalid_item_is_rejected_naming_the_field() throws Exception {
        long plan = newPlan(clinicA);
        long inactive = procedure(clinicA, "Blanqueamiento", null, "300", false);

        addItem(clinicA, plan, inactive, GENERAL, null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/procedure-inactive"));
        addItem(clinicA, plan, filling, "{\"kind\":\"TOOTH\",\"teeth\":[11],\"surfaces\":[\"OCLUSAL\"]}", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("location.surfaces"));
        addItem(clinicA, plan, filling, GENERAL, "-1")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("price"));
    }

    @Test
    void removing_an_item_recalculates_the_total() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, TOOTH_16_MO, null);
        long second = itemId(addItem(clinicA, plan, prophylaxis, GENERAL, null).andReturn(), 1);

        mockMvc.perform(delete(plans(clinicA.patientId()) + "/" + plan + "/items/" + second)
                .header("Authorization", clinicA.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.blocks[0].items.length()").value(1))
            .andExpect(jsonPath("$.blocks[0].total").value(80.00));
    }

    @Test
    void the_item_keeps_its_price_when_the_price_list_changes() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, TOOTH_16_MO, null);
        ownerExecute("UPDATE treatment_procedure SET price = 95 WHERE id = " + filling);

        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.blocks[0].items[0].price").value(80.00));
    }

    // --- Presentar ---

    @Test
    void presenting_freezes_the_budget() throws Exception {
        long plan = newPlan(clinicA);
        long item = itemId(addItem(clinicA, plan, filling, TOOTH_16_MO, null).andReturn(), 0);

        action(clinicA, plan, "present", null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PRESENTADO"))
            .andExpect(jsonPath("$.blocks[0].presentedAt").exists())
            .andExpect(jsonPath("$.blocks[0].presentedBy").value(clinicA.adminId()));

        addItem(clinicA, plan, prophylaxis, GENERAL, null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.currentStatus").value("PRESENTADO"));
        mockMvc.perform(delete(plans(clinicA.patientId()) + "/" + plan + "/items/" + item)
                .header("Authorization", clinicA.bearer()))
            .andExpect(status().isConflict());
    }

    @Test
    void an_empty_budget_cannot_be_presented() throws Exception {
        long plan = newPlan(clinicA);

        action(clinicA, plan, "present", null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-empty"));
    }

    // --- Aceptar o anular ---

    @Test
    void accepting_fixes_the_date_the_signer_and_the_approved_amount() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, TOOTH_16_MO, "70.00");
        addItem(clinicA, plan, prophylaxis, GENERAL, null);
        action(clinicA, plan, "present", null);

        action(clinicA, plan, "accept", null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACEPTADO"))
            .andExpect(jsonPath("$.blocks[0].acceptedAt").exists())
            .andExpect(jsonPath("$.blocks[0].signer.fullName").value("Dra. Admin"))
            .andExpect(jsonPath("$.blocks[0].approvedAmount").value(120.00))
            .andExpect(jsonPath("$.approvedAmount").value(120.00))
            .andExpect(jsonPath("$.realizedAmount").value(0))
            .andExpect(jsonPath("$.pendingAmount").value(120.00));
    }

    @Test
    void a_draft_cannot_be_accepted() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, GENERAL, null);

        action(clinicA, plan, "accept", null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-transition-not-allowed"))
            .andExpect(jsonPath("$.currentStatus").value("BORRADOR"));
    }

    @Test
    void the_patient_does_not_accept_and_the_plan_is_redone_copying_its_items() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, TOOTH_16_MO, "70.00");
        action(clinicA, plan, "present", null);

        action(clinicA, plan, "annul", "{\"reason\":\"el paciente pidió pensarlo\"}")
            .andExpect(jsonPath("$.status").value("ANULADO"))
            .andExpect(jsonPath("$.closeReason").value("el paciente pidió pensarlo"));
        createPlan(clinicA.bearer(), clinicA.patientId(), "{\"copyFromPlanId\":" + plan + "}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("BORRADOR"))
            .andExpect(jsonPath("$.copiedFromPlanId").value(plan))
            .andExpect(jsonPath("$.blocks[0].items[0].price").value(70.00))
            .andExpect(jsonPath("$.blocks[0].items[0].teeth[0]").value(16));
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.history[0].blocks[0].items.length()").value(1));
    }

    @Test
    void copying_an_abandoned_plan_takes_only_its_pending_items() throws Exception {
        long[] plan = acceptedPlan();
        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null).andExpect(status().isCreated());
        action(clinicA, plan[0], "abandon", "{\"reason\":\"no volvió\"}").andExpect(status().isOk());

        createPlan(clinicA.bearer(), clinicA.patientId(), "{\"copyFromPlanId\":" + plan[0] + "}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.blocks[0].items.length()").value(1))
            .andExpect(jsonPath("$.blocks[0].items[0].procedureName").value("Profilaxis"));
    }

    @Test
    void a_plan_with_nothing_to_copy_is_rejected() throws Exception {
        long empty = newPlan(clinicA);
        action(clinicA, empty, "annul", null).andExpect(status().isOk());
        createPlan(clinicA.bearer(), clinicA.patientId(), "{\"copyFromPlanId\":" + empty + "}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("copyFromPlanId"));

        long[] done = acceptedPlan();
        realize(clinicA.bearer(), clinicA.patientId(), filling, done[1], TOOTH_16_MO, null);
        realize(clinicA.bearer(), clinicA.patientId(), prophylaxis, done[2], GENERAL, null);
        action(clinicA, done[0], "abandon", "{\"reason\":\"se mudó\"}").andExpect(status().isOk());
        createPlan(clinicA.bearer(), clinicA.patientId(), "{\"copyFromPlanId\":" + done[0] + "}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].message").value("El plan abandonado no tiene ítems pendientes para copiar."));
    }

    // --- Avance ---

    @Test
    void realizing_an_item_marks_it_done_and_annulling_its_treatment_returns_it_to_pending() throws Exception {
        long[] plan = acceptedPlan();
        long treatment = idOf(realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.planItemId").value(plan[1]))
            .andReturn());

        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.blocks[0].items[0].progress").value("REALIZADO"))
            .andExpect(jsonPath("$.current.blocks[0].items[0].treatmentId").value(treatment))
            .andExpect(jsonPath("$.current.blocks[0].items[1].progress").value("PENDIENTE"))
            .andExpect(jsonPath("$.current.realizedAmount").value(70.00))
            .andExpect(jsonPath("$.current.pendingAmount").value(50.00));

        mockMvc.perform(post("/patients/" + clinicA.patientId() + "/treatments/" + treatment + "/annulment")
                .header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"pieza equivocada\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.blocks[0].items[0].progress").value("PENDIENTE"))
            .andExpect(jsonPath("$.current.realizedAmount").value(0));
    }

    @Test
    void annulling_the_treatment_of_a_finalized_plan_leaves_the_item_pending_and_the_plan_finalized() throws Exception {
        long[] plan = acceptedPlan();
        long first = idOf(realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null).andReturn());
        realize(clinicA.bearer(), clinicA.patientId(), prophylaxis, plan[2], GENERAL, null).andExpect(status().isCreated());
        action(clinicA, plan[0], "finalize", null).andExpect(status().isOk());

        mockMvc.perform(post("/patients/" + clinicA.patientId() + "/treatments/" + first + "/annulment")
                .header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"error\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current").value(nullValue()))
            .andExpect(jsonPath("$.history[0].status").value("FINALIZADO"))
            .andExpect(jsonPath("$.history[0].blocks[0].items[0].progress").value("PENDIENTE"))
            .andExpect(jsonPath("$.history[0].realizedAmount").value(50.00));
    }

    @Test
    void a_plan_not_accepted_has_no_progress() throws Exception {
        long plan = newPlan(clinicA);
        addItem(clinicA, plan, filling, GENERAL, null);
        action(clinicA, plan, "present", null);

        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.blocks[0].items[0].progress").value(nullValue()))
            .andExpect(jsonPath("$.current.realizedAmount").value(nullValue()))
            .andExpect(jsonPath("$.current.pendingAmount").value(nullValue()));
    }

    // --- Finalizar o abandonar ---

    @Test
    void finalizing_with_pending_items_is_rejected_saying_how_many() throws Exception {
        long[] plan = acceptedPlan();
        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null);

        action(clinicA, plan[0], "finalize", null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-pending-items"))
            .andExpect(jsonPath("$.pendingItems").value(1));
    }

    @Test
    void finalizing_with_everything_realized() throws Exception {
        long[] plan = acceptedPlan();
        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null);
        realize(clinicA.bearer(), clinicA.patientId(), prophylaxis, plan[2], GENERAL, null);

        action(clinicA, plan[0], "finalize", null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("FINALIZADO"))
            .andExpect(jsonPath("$.closedAt").exists())
            .andExpect(jsonPath("$.closedBy").value(clinicA.adminId()));
    }

    @Test
    void abandoning_keeps_pending_items_and_allows_a_new_plan() throws Exception {
        long[] plan = acceptedPlan();

        action(clinicA, plan[0], "abandon", "{\"reason\":\"el paciente no volvió\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ABANDONADO"))
            .andExpect(jsonPath("$.closeReason").value("el paciente no volvió"))
            .andExpect(jsonPath("$.blocks[0].items[0].progress").value("PENDIENTE"))
            .andExpect(jsonPath("$.blocks[0].items[1].progress").value("PENDIENTE"));
        newPlan(clinicA);
    }

    @Test
    void abandoning_requires_a_reason_and_an_accepted_plan() throws Exception {
        long[] plan = acceptedPlan();
        action(clinicA, plan[0], "abandon", "{\"reason\":\"  \"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("reason"));

        long other = patient(clinicA, "ACTIVE");
        history(clinicA, other, true);
        long draft = idOf(createPlan(clinicA.bearer(), other, "{}").andReturn());
        mockMvc.perform(post(plans(other) + "/" + draft + "/abandon").header("Authorization", clinicA.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.currentStatus").value("BORRADOR"));
    }

    @Test
    void transitions_outside_the_cycle_are_rejected_with_the_current_status() throws Exception {
        long[] plan = acceptedPlan();
        action(clinicA, plan[0], "present", null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.currentStatus").value("ACEPTADO"));
        action(clinicA, plan[0], "annul", null)
            .andExpect(status().isConflict());
        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null);
        realize(clinicA.bearer(), clinicA.patientId(), prophylaxis, plan[2], GENERAL, null);
        action(clinicA, plan[0], "finalize", null);
        action(clinicA, plan[0], "abandon", "{\"reason\":\"x\"}")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.currentStatus").value("FINALIZADO"));
    }

    // --- Capacidad clínica ---

    @Test
    void without_clinical_capacity_nothing_changes_and_nothing_is_read() throws Exception {
        long plan = newPlan(clinicA);
        Member member = member(clinicA, false);

        createPlan(member.bearer(), clinicA.patientId(), "{}")
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.reason").value("NO_CREDENTIAL"));
        mockMvc.perform(post(plans(clinicA.patientId()) + "/" + plan + "/items").header("Authorization", member.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"procedureId\":" + filling + ",\"location\":" + GENERAL + "}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", member.bearer()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type").value("/errors/clinical-capacity-required"))
            .andExpect(jsonPath("$.current").doesNotExist());
    }

    @Test
    void a_plan_of_another_clinic_does_not_exist() throws Exception {
        long planB = newPlan(clinicB);

        mockMvc.perform(get(plans(clinicB.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound());
        mockMvc.perform(post(plans(clinicA.patientId()) + "/" + planB + "/present").header("Authorization", clinicA.bearer()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-not-found"));
    }

    @Test
    void without_a_session_plans_are_unauthorized() throws Exception {
        mockMvc.perform(get(plans(clinicA.patientId()))).andExpect(status().isUnauthorized());
    }

    // --- Tratamiento realizado desde un ítem del plan ---

    @Test
    void an_item_is_realized_with_adjusted_location_and_amount() throws Exception {
        long[] plan = acceptedPlan();

        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], "{\"kind\":\"TOOTH\",\"teeth\":[17]}", "60.00")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.teeth[0]").value(17))
            .andExpect(jsonPath("$.price").value(60.00));
        mockMvc.perform(get(plans(clinicA.patientId())).header("Authorization", clinicA.bearer()))
            .andExpect(jsonPath("$.current.blocks[0].items[0].progress").value("REALIZADO"))
            .andExpect(jsonPath("$.current.realizedAmount").value(70.00));
    }

    @Test
    void an_item_already_realized_is_rejected_until_its_treatment_is_annulled() throws Exception {
        long[] plan = acceptedPlan();
        long first = idOf(realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null).andReturn());

        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-item-already-realized"));
        mockMvc.perform(post("/patients/" + clinicA.patientId() + "/treatments/" + first + "/annulment")
                .header("Authorization", clinicA.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"error\"}"));
        realize(clinicA.bearer(), clinicA.patientId(), filling, plan[1], TOOTH_16_MO, null)
            .andExpect(status().isCreated());
    }

    @Test
    void an_item_of_a_plan_not_accepted_or_of_another_patient_is_rejected() throws Exception {
        long other = patient(clinicA, "ACTIVE");
        history(clinicA, other, true);
        long draft = idOf(createPlan(clinicA.bearer(), other, "{}").andReturn());
        long draftItem = itemId(mockMvc.perform(post(plans(other) + "/" + draft + "/items").header("Authorization", clinicA.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{\"procedureId\":" + filling + ",\"location\":" + GENERAL + "}"))
            .andReturn(), 0);

        realize(clinicA.bearer(), other, filling, draftItem, GENERAL, null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-item-not-realizable"));
        long[] plan = acceptedPlan();
        realize(clinicA.bearer(), other, filling, plan[1], GENERAL, null)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("/errors/treatment-plan-item-not-realizable"));
    }

    @Test
    void another_procedure_than_the_item_is_rejected() throws Exception {
        long[] plan = acceptedPlan();

        realize(clinicA.bearer(), clinicA.patientId(), prophylaxis, plan[1], GENERAL, null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("procedureId"));
    }
}
