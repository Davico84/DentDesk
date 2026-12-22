package com.odontorisas.presentation.dto;

import com.odontorisas.service.subscription.PlatformSubscriptionService.PaymentData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Pago de una clínica a Dentdesk (add-subscriptions). Desde cuándo cubre lo decide el servidor. Que la transferencia no
 * sea futura lo valida el servicio con la fecha de Perú: {@code @PastOrPresent} usaría la zona del servidor.
 */
public record RegisterSubscriptionPaymentRequest(
    @NotBlank(message = "El plan es obligatorio")
    @Size(max = 30, message = "El plan no es válido")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "BASIC")
    String planCode,

    @NotNull(message = "El monto es obligatorio")
    @Positive(message = "El monto debe ser mayor que cero")
    @Digits(integer = 8, fraction = 2, message = "El monto admite hasta dos decimales")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "120.00", description = "Total pagado, en soles (PEN).")
    BigDecimal amount,

    @NotNull(message = "Los meses son obligatorios")
    @Min(value = 1, message = "Los meses van de 1 a 24")
    @Max(value = 24, message = "Los meses van de 1 a 24")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    Integer months,

    @NotNull(message = "La fecha de la transferencia es obligatoria")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Solo constancia: no cambia desde cuándo cubre.")
    LocalDate transferredOn,

    @NotBlank(message = "El número de operación es obligatorio")
    @Size(max = 60, message = "El número de operación admite hasta 60 caracteres")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "00451287")
    String operationNumber,

    @NotNull(message = "El identificador de la solicitud es obligatorio")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Identifica la solicitud: al reenviarla con los mismos datos se devuelve el periodo ya registrado.")
    UUID requestId) {

    public PaymentData toData() {
        return new PaymentData(planCode, amount, months, transferredOn, operationNumber, requestId);
    }
}
