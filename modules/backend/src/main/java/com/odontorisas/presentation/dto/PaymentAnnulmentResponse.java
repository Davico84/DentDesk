package com.odontorisas.presentation.dto;

import com.odontorisas.service.billing.PaymentAnnulmentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Anulación de un pago: motivo, quién y cuándo. */
public record PaymentAnnulmentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String annulledByName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant annulledAt) {

    static PaymentAnnulmentResponse from(PaymentAnnulmentView v) {
        return v == null ? null : new PaymentAnnulmentResponse(v.reason(), v.annulledByName(), v.annulledAt());
    }
}
