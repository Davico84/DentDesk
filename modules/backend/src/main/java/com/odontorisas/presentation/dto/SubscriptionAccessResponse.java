package com.odontorisas.presentation.dto;

import com.odontorisas.common.PlanModule;
import com.odontorisas.service.subscription.SubscriptionViews.Access;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Lo que cualquier miembro necesita saber de la suscripción: ni fechas ni montos (add-subscriptions D7). */
public record SubscriptionAccessResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "La clínica puede consultar e imprimir, pero no registrar.")
    boolean readOnly,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Módulos adicionales habilitados.")
    List<PlanModule> modules) {

    public static SubscriptionAccessResponse from(Access v) {
        return new SubscriptionAccessResponse(v.readOnly(), v.modules().stream().sorted().toList());
    }
}
