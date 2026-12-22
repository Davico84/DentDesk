package com.odontorisas.presentation.dto;

import com.odontorisas.service.subscription.SubscriptionViews.OrganizationDetail;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** La suscripción de una clínica para la plataforma, con todos sus periodos (add-subscriptions). */
public record PlatformSubscriptionDetailResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long organizationId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionStatusResponse status,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Del más reciente al más antiguo, con los anulados.")
    List<PlatformSubscriptionPeriodResponse> periods) {

    public static PlatformSubscriptionDetailResponse from(OrganizationDetail v) {
        return new PlatformSubscriptionDetailResponse(v.organizationId(), v.name(), v.slug(),
            SubscriptionStatusResponse.from(v.detail().status()),
            v.detail().periods().stream().map(PlatformSubscriptionPeriodResponse::from).toList());
    }
}
