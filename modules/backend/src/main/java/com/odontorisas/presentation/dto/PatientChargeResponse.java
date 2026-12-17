package com.odontorisas.presentation.dto;

import com.odontorisas.service.billing.PatientAccountService.ChargeView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Cargo de la cuenta: la lista cerrada de datos de un tratamiento que ve todo el personal (ADR-0023 D1). */
public record PatientChargeResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate performedOn,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String procedureName,
    String procedureCode,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal price,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String dentistName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean annulled) {

    static PatientChargeResponse from(ChargeView c) {
        return new PatientChargeResponse(c.performedOn(), c.procedureName(), c.procedureCode(), c.price(),
            c.dentistName(), c.annulled());
    }
}
