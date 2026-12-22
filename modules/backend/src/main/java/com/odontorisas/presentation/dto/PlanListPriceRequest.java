package com.odontorisas.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Precio mensual de lista de un plan (add-subscriptions). */
public record PlanListPriceRequest(
    @NotNull(message = "El precio es obligatorio")
    @Positive(message = "El precio debe ser mayor que cero")
    @Digits(integer = 8, fraction = 2, message = "El precio admite hasta dos decimales")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "120.00", description = "En soles (PEN) por mes.")
    BigDecimal listPrice) {
}
