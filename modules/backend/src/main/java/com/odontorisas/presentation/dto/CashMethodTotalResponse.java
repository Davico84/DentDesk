package com.odontorisas.presentation.dto;

import com.odontorisas.common.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Total del día de un medio de pago, sin los pagos anulados. */
public record CashMethodTotalResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod method,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal total) {
}
