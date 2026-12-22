package com.odontorisas.presentation.dto;

import com.odontorisas.service.subscription.SubscriptionViews.OrganizationSubscription;
import io.swagger.v3.oas.annotations.media.Schema;

/** Una clínica en la lista de la plataforma, sin datos de pacientes ni del personal (add-subscriptions). */
public record PlatformOrganizationSubscriptionResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long organizationId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionStatusResponse status) {

    public static PlatformOrganizationSubscriptionResponse from(OrganizationSubscription v) {
        return new PlatformOrganizationSubscriptionResponse(v.organizationId(), v.name(), v.slug(),
            SubscriptionStatusResponse.from(v.status()));
    }
}
