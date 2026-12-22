package com.odontorisas.presentation.dto;

import com.odontorisas.common.SubscriptionPeriodKind;
import com.odontorisas.service.subscription.SubscriptionViews.ClinicDetail;
import com.odontorisas.service.subscription.SubscriptionViews.PeriodView;
import com.odontorisas.service.subscription.SubscriptionViews.PlanView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** La suscripción de la propia clínica, solo para su {@code ADMIN} (add-subscriptions D7). */
public record SubscriptionDetailResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionStatusResponse status,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Del más reciente al más antiguo, con los anulados.")
    List<Period> periods,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Planes que se ofrecen hoy.")
    List<Plan> plans) {

    /** Sin el motivo interno de una cortesía o anulación ni quién la registró: son notas de Dentdesk. */
    @Schema(name = "SubscriptionPeriodResponse")
    public record Period(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionPeriodKind kind,
        String planName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate coversFrom,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate coversUntil,
        @Schema(description = "En soles (PEN); solo en un pago.") BigDecimal amount,
        @Schema(description = "Solo en un pago.") String operationNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean annulled) {

        static Period from(PeriodView v) {
            return new Period(v.id(), v.kind(), v.planName(), v.coversFrom(), v.coversUntil(), v.amount(),
                v.operationNumber(), v.annulment() != null);
        }
    }

    @Schema(name = "SubscriptionPlanOfferResponse")
    public record Plan(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(description = "Precio mensual en soles (PEN). Ausente si hay que consultarlo: no significa gratis.")
        BigDecimal listPrice) {

        static Plan from(PlanView v) {
            return new Plan(v.code(), v.name(), v.listPrice());
        }
    }

    public static SubscriptionDetailResponse from(ClinicDetail v) {
        return new SubscriptionDetailResponse(SubscriptionStatusResponse.from(v.detail().status()),
            v.detail().periods().stream().map(Period::from).toList(), v.plans().stream().map(Plan::from).toList());
    }
}
