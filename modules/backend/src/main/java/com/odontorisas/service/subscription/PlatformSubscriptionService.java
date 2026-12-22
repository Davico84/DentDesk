package com.odontorisas.service.subscription;

import com.odontorisas.common.FieldValidationException;
import com.odontorisas.common.IdentityContext;
import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.SubscriptionPeriodKind;
import com.odontorisas.persistence.entity.Organization;
import com.odontorisas.persistence.entity.SubscriptionPeriod;
import com.odontorisas.persistence.entity.SubscriptionPeriodAnnulment;
import com.odontorisas.persistence.entity.SubscriptionPlan;
import com.odontorisas.persistence.repository.OrganizationRepository;
import com.odontorisas.persistence.repository.PlatformAdminRepository;
import com.odontorisas.persistence.repository.SubscriptionPeriodAnnulmentRepository;
import com.odontorisas.persistence.repository.SubscriptionPeriodRepository;
import com.odontorisas.persistence.repository.SubscriptionPlanRepository;
import com.odontorisas.service.subscription.SubscriptionReader.Ledger;
import com.odontorisas.service.subscription.SubscriptionViews.OrganizationDetail;
import com.odontorisas.service.subscription.SubscriptionViews.OrganizationSubscription;
import com.odontorisas.service.subscription.SubscriptionViews.PeriodView;
import com.odontorisas.service.subscription.SubscriptionViews.PlanView;
import com.odontorisas.service.subscription.SubscriptionViews.RegisteredPeriod;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Lo que hace la plataforma con las suscripciones (add-subscriptions D3, D4, D7): consultar, registrar pagos y
 * cortesías, anular y fijar precios. Corre sin organización en el contexto; nunca adopta la de la clínica (ADR-0024).
 *
 * <p>Registrar y anular bloquean primero la fila de la organización: los cambios de una clínica van en serie. Es el
 * único bloqueo de las dos operaciones.
 */
@Service
@Transactional
public class PlatformSubscriptionService {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String REQUEST_UNIQUE = "ux_subscription_period_request";

    private final PlatformAdminRepository platformAdmins;
    private final OrganizationRepository organizations;
    private final SubscriptionPeriodRepository periods;
    private final SubscriptionPeriodAnnulmentRepository annulments;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionReader reader;
    private final PeruToday today;

    public PlatformSubscriptionService(PlatformAdminRepository platformAdmins, OrganizationRepository organizations,
                                       SubscriptionPeriodRepository periods,
                                       SubscriptionPeriodAnnulmentRepository annulments,
                                       SubscriptionPlanRepository plans, SubscriptionReader reader, PeruToday today) {
        this.platformAdmins = platformAdmins;
        this.organizations = organizations;
        this.periods = periods;
        this.annulments = annulments;
        this.plans = plans;
        this.reader = reader;
        this.today = today;
    }

    /** {@code requestId} identifica la solicitud: reenviarla no registra otro periodo (D3). */
    public record PaymentData(String planCode, BigDecimal amount, int months, LocalDate transferredOn,
                              String operationNumber, UUID requestId) {}

    public record CourtesyData(int days, String reason, UUID requestId) {}

    /** De la que vence antes a la que vence después. */
    @Transactional(readOnly = true)
    public List<OrganizationSubscription> organizations() {
        requirePlatformAdmin();
        return organizations.findAll().stream()
            .map(o -> new OrganizationSubscription(o.getId(), o.getName(), o.getSlug(),
                reader.status(reader.ledger(o))))
            .sorted(Comparator.comparing((OrganizationSubscription o) -> o.status().coveredUntil())
                .thenComparing(OrganizationSubscription::organizationId))
            .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationDetail organization(Long organizationId) {
        requirePlatformAdmin();
        Organization organization = organizations.findById(organizationId)
            .orElseThrow(OrganizationNotFoundException::new);
        return new OrganizationDetail(organization.getId(), organization.getName(), organization.getSlug(),
            reader.detail(reader.ledger(organization)));
    }

    public RegisteredPeriod registerPayment(Long organizationId, PaymentData data) {
        String operationNumber = data.operationNumber().strip();
        return register(organizationId, data.requestId(),
            existing -> existing.getKind() == SubscriptionPeriodKind.PAYMENT
                && existing.getPlanCode().equals(data.planCode())
                && existing.getAmount().compareTo(data.amount()) == 0
                && existing.getMonths() == data.months()
                && existing.getTransferredOn().equals(data.transferredOn())
                && existing.getOperationNumber().equals(operationNumber),
            ledger -> {
                if (data.transferredOn().isAfter(today.date())) {
                    throw new FieldValidationException("transferredOn",
                        "La fecha de la transferencia no puede ser posterior a hoy.");
                }
                plans.findById(data.planCode()).filter(SubscriptionPlan::isActive)
                    .orElseThrow(() -> new FieldValidationException("planCode", "El plan no existe o ya no se ofrece."));
                LocalDate from = nextStart(ledger);
                return SubscriptionPeriod.builder()
                    .kind(SubscriptionPeriodKind.PAYMENT)
                    .planCode(data.planCode())
                    .coversFrom(from)
                    .coversUntil(SubscriptionPolicy.endOfMonths(from, data.months()))
                    .amount(data.amount())
                    .months(data.months())
                    .transferredOn(data.transferredOn())
                    .operationNumber(operationNumber);
            });
    }

    /** Conserva el plan del último periodo; sin ninguno, prolonga la prueba con todos los módulos. */
    public RegisteredPeriod grantCourtesy(Long organizationId, CourtesyData data) {
        String reason = data.reason().strip();
        return register(organizationId, data.requestId(),
            existing -> existing.getKind() == SubscriptionPeriodKind.COURTESY
                && existing.getCoversUntil().equals(SubscriptionPolicy.endOfDays(existing.getCoversFrom(), data.days()))
                && existing.getReason().equals(reason),
            ledger -> {
                LocalDate from = nextStart(ledger);
                SubscriptionPeriod last = ledger.last();
                return SubscriptionPeriod.builder()
                    .kind(SubscriptionPeriodKind.COURTESY)
                    .planCode(last == null ? null : last.getPlanCode())
                    .coversFrom(from)
                    .coversUntil(SubscriptionPolicy.endOfDays(from, data.days()))
                    .reason(reason);
            });
    }

    private RegisteredPeriod register(Long organizationId, UUID requestId,
                                      Predicate<SubscriptionPeriod> isSameRequest,
                                      Function<Ledger, SubscriptionPeriod.SubscriptionPeriodBuilder> newPeriod) {
        requirePlatformAdmin();
        Organization organization = lock(organizationId);

        SubscriptionPeriod existing = periods.findByRequestId(requestId).orElse(null);
        if (existing != null) {
            if (!existing.getOrganizationId().equals(organizationId) || !isSameRequest.test(existing)) {
                throw new SubscriptionRequestReusedException();
            }
            SubscriptionPeriodAnnulment annulment = reader.ledger(organization).annulments().get(existing.getId());
            return new RegisteredPeriod(reader.view(existing, annulment), false);
        }

        SubscriptionPeriod period = newPeriod.apply(reader.ledger(organization))
            .organizationId(organizationId)
            .requestId(requestId)
            .registeredAt(today.instant())
            .registeredByUserId(IdentityContext.get())
            .build();
        try {
            period = periods.saveAndFlush(period);
        } catch (DataIntegrityViolationException e) {
            // El mismo identificador en dos clínicas a la vez: cada una bloqueó una fila distinta (D3).
            if (isUniqueViolationOf(e, REQUEST_UNIQUE)) {
                throw new SubscriptionRequestReusedException();
            }
            throw e;
        }
        return new RegisteredPeriod(reader.view(period, null), true);
    }

    /** Solo el último sin anular: quitar uno intermedio abriría un hueco (D4). */
    public PeriodView annul(Long organizationId, Long periodId, String reason) {
        requirePlatformAdmin();
        Ledger ledger = reader.ledger(lock(organizationId));
        SubscriptionPeriod period = periods.findByIdAndOrganizationId(periodId, organizationId)
            .orElseThrow(SubscriptionPeriodNotFoundException::new);
        if (ledger.annulments().containsKey(periodId)) {
            throw new SubscriptionPeriodAlreadyAnnulledException();
        }
        if (!Objects.requireNonNull(ledger.last()).getId().equals(periodId)) {
            throw new SubscriptionPeriodNotLastException();
        }
        SubscriptionPeriodAnnulment annulment = annulments.saveAndFlush(SubscriptionPeriodAnnulment.builder()
            .organizationId(organizationId)
            .periodId(periodId)
            .reason(reason.strip())
            .annulledAt(today.instant())
            .annulledByUserId(IdentityContext.get())
            .build());
        return reader.view(period, annulment);
    }

    @Transactional(readOnly = true)
    public List<PlanView> plans() {
        requirePlatformAdmin();
        return reader.plans();
    }

    /** No toca los pagos ya registrados: cada uno guarda su monto. */
    public PlanView setListPrice(String planCode, BigDecimal listPrice) {
        requirePlatformAdmin();
        SubscriptionPlan plan = plans.findById(planCode).orElseThrow(SubscriptionPlanNotFoundException::new);
        plan.setListPrice(listPrice);
        return SubscriptionReader.planView(plans.saveAndFlush(plan));
    }

    private LocalDate nextStart(Ledger ledger) {
        return SubscriptionPolicy.nextPeriodStart(today.date(), ledger.coveredUntil());
    }

    private Organization lock(Long organizationId) {
        return organizations.lockById(organizationId).orElseThrow(OrganizationNotFoundException::new);
    }

    /** Segunda barrera además de la ruta y el rol, como en el alta de clínicas. */
    private void requirePlatformAdmin() {
        Long userId = IdentityContext.get();
        if (userId == null || OrganizationContext.get() != null || !platformAdmins.existsByUserId(userId)) {
            throw new AccessDeniedException("Solo un administrador de plataforma administra suscripciones.");
        }
    }

    private static boolean isUniqueViolationOf(Throwable error, String constraint) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())
                && String.valueOf(sql.getMessage()).contains(constraint)) {
                return true;
            }
        }
        return false;
    }
}
