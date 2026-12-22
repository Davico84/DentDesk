package com.odontorisas.presentation.dto;

import com.odontorisas.common.PlanModule;
import com.odontorisas.service.subscription.SubscriptionViews.PlanView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** Un plan del catálogo, para la plataforma (add-subscriptions). */
public record SubscriptionPlanResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "BASIC") String code,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Básico") String name,
    @Schema(description = "Precio mensual en soles (PEN). Ausente si todavía no tiene precio: no significa gratis.")
    BigDecimal listPrice,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Si se ofrece.") boolean active,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PlanModule> modules) {

    public static SubscriptionPlanResponse from(PlanView v) {
        return new SubscriptionPlanResponse(v.code(), v.name(), v.listPrice(), v.active(),
            v.modules().stream().sorted().toList());
    }
}
