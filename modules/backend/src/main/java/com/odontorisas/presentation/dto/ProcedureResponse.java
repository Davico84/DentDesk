package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatment.TreatmentProcedureService.ProcedureView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Procedimiento del tarifario. Sin código = {@code null}. */
public record ProcedureResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "3") Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Obturación simple") String name,
    @Schema(example = "D2140") String code,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "80.00", description = "En soles (PEN)") BigDecimal price,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean active) {

    public static ProcedureResponse from(ProcedureView view) {
        return new ProcedureResponse(view.id(), view.name(), view.code(), view.price(), view.active());
    }
}
