package com.odontorisas.service.subscription;

import com.odontorisas.common.PlanModule;
import com.odontorisas.common.SubscriptionPeriodKind;
import com.odontorisas.common.SubscriptionState;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Lo que los servicios de suscripción entregan a la API. */
public final class SubscriptionViews {

    private SubscriptionViews() {
    }

    /** {@code listPrice} es {@code null} si todavía no tiene precio: nunca significa gratis. */
    public record PlanView(String code, String name, BigDecimal listPrice, boolean active, Set<PlanModule> modules) {}

    /**
     * Situación de una clínica hoy. {@code coveredUntil} incluye los periodos ya pagados por adelantado;
     * {@code daysLeft} es 0 el último día cubierto y negativo después. {@code planName} es {@code null} en la prueba y
     * en la cortesía que la prolonga.
     */
    public record Status(SubscriptionState state, LocalDate trialEndsOn, LocalDate coveredUntil, LocalDate readOnlyFrom,
                         long daysLeft, boolean expiresSoon, String planCode, String planName) {}

    public record PeriodView(Long id, SubscriptionPeriodKind kind, String planCode, String planName,
                             LocalDate coversFrom, LocalDate coversUntil, BigDecimal amount, Integer months,
                             LocalDate transferredOn, String operationNumber, String reason, Instant registeredAt,
                             String registeredByName, AnnulmentView annulment) {}

    public record AnnulmentView(String reason, Instant annulledAt) {}

    /** Los periodos van del más reciente al más antiguo, con los anulados. */
    public record Detail(Status status, List<PeriodView> periods) {}

    /** Detalle de la propia clínica, con los planes que se ofrecen. */
    public record ClinicDetail(Detail detail, List<PlanView> plans) {}

    /** Lo que puede saber cualquier miembro: ni fechas ni montos. */
    public record Access(boolean readOnly, Set<PlanModule> modules) {}

    public record OrganizationSubscription(Long organizationId, String name, String slug, Status status) {}

    public record OrganizationDetail(Long organizationId, String name, String slug, Detail detail) {}

    /** {@code created} es falso cuando la solicitud ya había registrado el periodo que se devuelve. */
    public record RegisteredPeriod(PeriodView period, boolean created) {}
}
