package com.odontorisas.presentation.dto;

import com.odontorisas.common.PaymentMethod;
import com.odontorisas.service.billing.CashRegisterService.CashPaymentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Un pago visto desde la caja: con su paciente. */
public record CashPaymentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long patientId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String patientName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal amount,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod method,
    String reference,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate paidOn,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant registeredAt,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String registeredByName,
    PaymentAnnulmentResponse annulment) {

    static CashPaymentResponse from(CashPaymentView v) {
        return new CashPaymentResponse(v.id(), v.patientId(), v.patientName(), v.amount(), v.method(), v.reference(),
            v.paidOn(), v.registeredAt(), v.registeredByName(), PaymentAnnulmentResponse.from(v.annulment()));
    }
}
