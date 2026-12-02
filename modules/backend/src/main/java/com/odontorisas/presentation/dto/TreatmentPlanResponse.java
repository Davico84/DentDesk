package com.odontorisas.presentation.dto;

import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.service.treatmentplan.TreatmentPlanService.PlanView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Un plan de tratamiento con sus presupuestos. Los montos aprobado, realizado y pendiente solo existen cuando el
 * presupuesto fue aceptado (add-treatment-plans design.md D4).
 */
public record TreatmentPlanResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long patientId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TreatmentPlanStatus status,
    Long copiedFromPlanId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
    Instant closedAt,
    Long closedBy,
    String closeReason,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TreatmentPlanBlockResponse> blocks,
    BigDecimal approvedAmount,
    BigDecimal realizedAmount,
    BigDecimal pendingAmount) {

    public static TreatmentPlanResponse from(PlanView v) {
        return v == null ? null : new TreatmentPlanResponse(v.id(), v.patientId(), v.status(), v.copiedFromPlanId(),
            v.createdAt(), v.closedAt(), v.closedBy(), v.closeReason(),
            v.blocks().stream().map(TreatmentPlanBlockResponse::from).toList(), v.approvedAmount(), v.realizedAmount(),
            v.pendingAmount());
    }
}
