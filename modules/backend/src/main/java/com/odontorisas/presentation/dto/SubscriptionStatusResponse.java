package com.odontorisas.presentation.dto;

import com.odontorisas.common.SubscriptionState;
import com.odontorisas.service.subscription.SubscriptionViews.Status;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Situación de una clínica hoy, calculada por el servidor con la fecha de Perú (add-subscriptions). */
public record SubscriptionStatusResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionState state,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Último día de la prueba gratis, inclusive.")
    LocalDate trialEndsOn,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Último día cubierto, inclusive; cuenta los periodos pagados por adelantado.")
    LocalDate coveredUntil,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Primer día en solo lectura si no se registra nada más.")
    LocalDate readOnlyFrom,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Días hasta el último cubierto: 0 ese mismo día, negativo después.")
    long daysLeft,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Si corresponde avisar que vence: sigue cubierta y faltan 7 días o menos.")
    boolean expiresSoon,
    @Schema(description = "Plan que rige hoy. Ausente en la prueba y en la cortesía que la prolonga.") String planCode,
    String planName) {

    public static SubscriptionStatusResponse from(Status s) {
        return new SubscriptionStatusResponse(s.state(), s.trialEndsOn(), s.coveredUntil(), s.readOnlyFrom(),
            s.daysLeft(), s.expiresSoon(), s.planCode(), s.planName());
    }
}
