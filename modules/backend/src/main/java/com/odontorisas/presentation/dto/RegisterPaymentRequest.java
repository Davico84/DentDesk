package com.odontorisas.presentation.dto;

import com.odontorisas.common.PaymentMethod;
import com.odontorisas.service.billing.PatientAccountService.PaymentData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Registrar un pago a cuenta (add-patient-billing). No lleva fecha ni autor: los fija el servidor. El medio llega como
 * texto para que uno fuera de la lista se rechace señalando el campo, y no como un JSON ilegible.
 */
public record RegisterPaymentRequest(
    @NotNull(message = "El monto es obligatorio")
    @Positive(message = "El monto debe ser mayor que cero")
    @Digits(integer = 8, fraction = 2, message = "El monto admite hasta dos decimales")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "200.00", description = "En soles (PEN).")
    BigDecimal amount,

    @NotNull(message = "El medio de pago es obligatorio")
    @Pattern(regexp = "CASH|YAPE|PLIN|TRANSFER|CARD", message = "El medio de pago no es válido")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = PaymentMethod.class, example = "YAPE")
    String method,

    @Size(max = 60, message = "La referencia admite hasta 60 caracteres")
    @Schema(example = "8812", description = "Número de operación u otra referencia. En blanco se guarda sin referencia.")
    String reference,

    @NotNull(message = "El identificador de la solicitud es obligatorio")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Identifica la solicitud: al reenviarla con los mismos datos se devuelve el pago ya registrado.")
    UUID requestId) {

    public PaymentData toData() {
        return new PaymentData(amount, PaymentMethod.valueOf(method), reference, requestId);
    }
}
