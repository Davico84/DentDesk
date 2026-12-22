package com.odontorisas.presentation.dto;

import com.odontorisas.common.SubscriptionPeriodKind;
import com.odontorisas.service.subscription.SubscriptionViews.PeriodView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Un pago o una cortesía, como lo ve la plataforma: con su operación y quién lo registró (add-subscriptions). */
public record PlatformSubscriptionPeriodResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionPeriodKind kind,
    String planCode,
    String planName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate coversFrom,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate coversUntil,
    @Schema(description = "En soles (PEN); solo en un pago.") BigDecimal amount,
    @Schema(description = "Solo en un pago.") Integer months,
    @Schema(description = "Solo en un pago.") LocalDate transferredOn,
    @Schema(description = "Solo en un pago.") String operationNumber,
    @Schema(description = "Solo en una cortesía.") String reason,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant registeredAt,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String registeredByName,
    SubscriptionAnnulmentResponse annulment) {

    public static PlatformSubscriptionPeriodResponse from(PeriodView v) {
        return new PlatformSubscriptionPeriodResponse(v.id(), v.kind(), v.planCode(), v.planName(), v.coversFrom(),
            v.coversUntil(), v.amount(), v.months(), v.transferredOn(), v.operationNumber(), v.reason(),
            v.registeredAt(), v.registeredByName(), SubscriptionAnnulmentResponse.from(v.annulment()));
    }
}
