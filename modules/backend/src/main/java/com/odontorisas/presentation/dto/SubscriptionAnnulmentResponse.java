package com.odontorisas.presentation.dto;

import com.odontorisas.service.subscription.SubscriptionViews.AnnulmentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Anulación de un periodo (add-subscriptions). */
public record SubscriptionAnnulmentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant annulledAt) {

    static SubscriptionAnnulmentResponse from(AnnulmentView v) {
        return v == null ? null : new SubscriptionAnnulmentResponse(v.reason(), v.annulledAt());
    }
}
