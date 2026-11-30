package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatment.TreatmentService.PatientTreatments;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/**
 * Tratamientos del paciente, del más reciente al más antiguo (add-treatments design.md D7). {@code totalRegistered}
 * suma solo los no anulados; {@code enabledForTreatment} dice si se puede registrar (Historia Clínica sellada).
 */
public record PatientTreatmentsResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TreatmentResponse> items,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal totalRegistered,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean enabledForTreatment) {

    public static PatientTreatmentsResponse from(PatientTreatments p) {
        return new PatientTreatmentsResponse(p.items().stream().map(TreatmentResponse::from).toList(),
            p.totalRegistered(), p.enabledForTreatment());
    }
}
