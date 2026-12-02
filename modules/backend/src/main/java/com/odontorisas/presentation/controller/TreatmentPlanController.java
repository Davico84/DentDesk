package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.CreateTreatmentPlanRequest;
import com.odontorisas.presentation.dto.PatientTreatmentPlansResponse;
import com.odontorisas.presentation.dto.TreatmentPlanItemRequest;
import com.odontorisas.presentation.dto.TreatmentPlanReasonRequest;
import com.odontorisas.presentation.dto.TreatmentPlanResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.treatmentplan.TreatmentPlanService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Plan de tratamiento del paciente y su presupuesto (add-treatment-plans design.md D7). Todo es dato clínico: leer y
 * escribir exigen capacidad clínica (403 con el motivo). Un paciente o plan de otra clínica responde 404. Las
 * transiciones fuera de la matriz responden 409 con el estado actual ({@code currentStatus}).
 */
@RestController
@RequestMapping("/patients/{patientId}/treatment-plans")
@Tag(name = "treatment-plans", description = "Plan de tratamiento y presupuesto del paciente")
public class TreatmentPlanController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final TreatmentPlanService planService;

    public TreatmentPlanController(TreatmentPlanService planService) {
        this.planService = planService;
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Plan vivo (si lo hay) e historial, con ítems, montos y avance.",
            content = @Content(mediaType = "application/json",
                schema = @Schema(implementation = PatientTreatmentPlansResponse.class))),
        @ApiResponse(responseCode = "403", description = "Sin capacidad clínica (`/errors/clinical-capacity-required`); "
            + "nunca datos parciales.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "El paciente no existe en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping
    public PatientTreatmentPlansResponse listTreatmentPlans(@PathVariable Long patientId) {
        return PatientTreatmentPlansResponse.from(planService.plansOf(patientId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Plan creado en borrador con su presupuesto original.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class))),
        @ApiResponse(responseCode = "400", description = "`copyFromPlanId` no es un plan anulado o abandonado del paciente.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "409", description = "Ya hay un plan vivo (`/errors/treatment-plan-already-live`, con "
            + "`currentPlanId`), Historia no sellada (`/errors/clinical-history-not-completed`) o paciente inactivo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TreatmentPlanResponse createTreatmentPlan(@PathVariable Long patientId,
                                                     @RequestBody(required = false) CreateTreatmentPlanRequest request) {
        return TreatmentPlanResponse.from(planService.create(patientId,
            request == null ? null : request.copyFromPlanId()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ítem agregado al presupuesto en borrador.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class))),
        @ApiResponse(responseCode = "400", description = "Procedimiento inexistente, ubicación incoherente o importe "
            + "inválido.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "409", description = "El plan no está en borrador o el procedimiento está desactivado.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{planId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public TreatmentPlanResponse addTreatmentPlanItem(@PathVariable Long patientId, @PathVariable Long planId,
                                                      @Valid @RequestBody TreatmentPlanItemRequest request) {
        return TreatmentPlanResponse.from(planService.addItem(patientId, planId, request.toData()));
    }

    @ApiResponse(responseCode = "200", description = "Ítem actualizado (solo en borrador).",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class)))
    @PutMapping("/{planId}/items/{itemId}")
    public TreatmentPlanResponse updateTreatmentPlanItem(@PathVariable Long patientId, @PathVariable Long planId,
                                                         @PathVariable Long itemId,
                                                         @Valid @RequestBody TreatmentPlanItemRequest request) {
        return TreatmentPlanResponse.from(planService.updateItem(patientId, planId, itemId, request.toData()));
    }

    @ApiResponse(responseCode = "200", description = "Ítem quitado (solo en borrador).",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class)))
    @DeleteMapping("/{planId}/items/{itemId}")
    public TreatmentPlanResponse removeTreatmentPlanItem(@PathVariable Long patientId, @PathVariable Long planId,
                                                         @PathVariable Long itemId) {
        return TreatmentPlanResponse.from(planService.removeItem(patientId, planId, itemId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Presentado: el presupuesto queda congelado.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class))),
        @ApiResponse(responseCode = "409", description = "Presupuesto vacío (`/errors/treatment-plan-empty`) o transición "
            + "no admitida (`/errors/treatment-plan-transition-not-allowed`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{planId}/present")
    public TreatmentPlanResponse presentTreatmentPlan(@PathVariable Long patientId, @PathVariable Long planId) {
        return TreatmentPlanResponse.from(planService.present(patientId, planId));
    }

    @ApiResponse(responseCode = "200", description = "Aceptado: fecha, firma del profesional y monto aprobado.",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class)))
    @PostMapping("/{planId}/accept")
    public TreatmentPlanResponse acceptTreatmentPlan(@PathVariable Long patientId, @PathVariable Long planId) {
        return TreatmentPlanResponse.from(planService.accept(patientId, planId));
    }

    @ApiResponse(responseCode = "200", description = "Anulado (desde borrador o presentado), con motivo opcional.",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class)))
    @PostMapping("/{planId}/annul")
    public TreatmentPlanResponse annulTreatmentPlan(@PathVariable Long patientId, @PathVariable Long planId,
                                                    @Valid @RequestBody(required = false) TreatmentPlanReasonRequest request) {
        return TreatmentPlanResponse.from(planService.annul(patientId, planId, request == null ? null : request.reason()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Finalizado.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class))),
        @ApiResponse(responseCode = "409", description = "Quedan ítems pendientes (`/errors/treatment-plan-pending-items`, "
            + "con `pendingItems`) o el plan no está aceptado.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{planId}/finalize")
    public TreatmentPlanResponse finalizeTreatmentPlan(@PathVariable Long patientId, @PathVariable Long planId) {
        return TreatmentPlanResponse.from(planService.finalizePlan(patientId, planId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Abandonado: lo pendiente queda como histórico.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentPlanResponse.class))),
        @ApiResponse(responseCode = "400", description = "Sin motivo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class)))
    })
    @PostMapping("/{planId}/abandon")
    public TreatmentPlanResponse abandonTreatmentPlan(@PathVariable Long patientId, @PathVariable Long planId,
                                                      @Valid @RequestBody TreatmentPlanReasonRequest request) {
        return TreatmentPlanResponse.from(planService.abandon(patientId, planId, request.reason()));
    }
}
