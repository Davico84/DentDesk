package com.odontorisas.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Crear el plan del paciente, vacío o copiando los ítems de uno anulado o abandonado (design D6). */
public record CreateTreatmentPlanRequest(
    @Schema(description = "Plan anulado o abandonado del mismo paciente cuyos ítems se copian.") Long copyFromPlanId) {
}
