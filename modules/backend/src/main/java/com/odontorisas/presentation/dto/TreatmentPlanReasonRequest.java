package com.odontorisas.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Motivo de anular (opcional) o de abandonar (obligatorio, lo exige el servicio) un plan. */
public record TreatmentPlanReasonRequest(
    @Size(max = 500, message = "El motivo admite hasta 500 caracteres")
    @Schema(example = "El paciente no volvió")
    String reason) {
}
