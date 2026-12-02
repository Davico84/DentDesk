package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatmentplan.TreatmentPlanService.BlockView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Un presupuesto del plan (el 1 es el original): estado, presentación, aceptación firmada, monto e ítems. */
public record TreatmentPlanBlockResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int number,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"BORRADOR", "PRESENTADO", "ACEPTADO", "ANULADO"})
    String status,
    Instant presentedAt,
    Long presentedBy,
    Instant acceptedAt,
    Long acceptedBy,
    SignerResponse signer,
    @Schema(description = "Monto aprobado, fijado al aceptar.") BigDecimal approvedAmount,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Suma de los ítems.") BigDecimal total,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TreatmentPlanItemResponse> items) {

    public static TreatmentPlanBlockResponse from(BlockView v) {
        return new TreatmentPlanBlockResponse(v.id(), v.number(), v.status(), v.presentedAt(), v.presentedBy(),
            v.acceptedAt(), v.acceptedBy(), SignerResponse.from(v.signer()), v.approvedAmount(), v.total(),
            v.items().stream().map(TreatmentPlanItemResponse::from).toList());
    }
}
