package com.odontorisas.presentation.dto;

import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.service.treatmentplan.TreatmentPlanService.ItemView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** Un ítem del presupuesto. {@code progress} solo existe en planes con presupuesto aceptado (derivado, design D4). */
public record TreatmentPlanItemResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long procedureId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String procedureName,
    String procedureCode,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal price,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TreatmentLocationKind locationKind,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Integer> teeth,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ToothSurface> surfaces,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int position,
    @Schema(allowableValues = {"REALIZADO", "PENDIENTE"}) String progress,
    @Schema(description = "Tratamiento sin anular que realiza el ítem, si lo hay.") Long treatmentId) {

    public static TreatmentPlanItemResponse from(ItemView v) {
        return new TreatmentPlanItemResponse(v.id(), v.procedureId(), v.procedureName(), v.procedureCode(), v.price(),
            v.locationKind(), v.teeth(), v.surfaces(), v.position(), v.progress() == null ? null : v.progress().name(),
            v.treatmentId());
    }
}
