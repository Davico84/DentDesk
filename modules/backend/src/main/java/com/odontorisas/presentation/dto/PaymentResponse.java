package com.odontorisas.presentation.dto;

import com.odontorisas.common.PaymentMethod;
import com.odontorisas.service.billing.PatientAccountService.PaymentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Un pago de la cuenta del paciente y, si está anulado, su anulación (add-patient-billing design.md D5). */
public record PaymentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal amount,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod method,
    String reference,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Día en la zona horaria de la clínica.")
    LocalDate paidOn,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant registeredAt,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String registeredByName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Saldo que quedó tras el pago; negativo = a favor del paciente. No cambia después.")
    BigDecimal balanceAfter,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Si quien consulta puede anularlo ahora.")
    boolean annullable,
    PaymentAnnulmentResponse annulment) {

    public static PaymentResponse from(PaymentView v) {
        return new PaymentResponse(v.id(), v.amount(), v.method(), v.reference(), v.paidOn(), v.registeredAt(),
            v.registeredByName(), v.balanceAfter(), v.annullable(), PaymentAnnulmentResponse.from(v.annulment()));
    }
}
