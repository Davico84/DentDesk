package com.odontorisas.service.subscription;

import com.odontorisas.common.PlanModule;
import com.odontorisas.common.SubscriptionState;
import com.odontorisas.persistence.entity.Organization;
import com.odontorisas.persistence.entity.SubscriptionPeriod;
import com.odontorisas.persistence.entity.SubscriptionPeriodAnnulment;
import com.odontorisas.persistence.entity.SubscriptionPlan;
import com.odontorisas.persistence.entity.User;
import com.odontorisas.persistence.repository.SubscriptionPeriodAnnulmentRepository;
import com.odontorisas.persistence.repository.SubscriptionPeriodRepository;
import com.odontorisas.persistence.repository.SubscriptionPlanRepository;
import com.odontorisas.persistence.repository.UserRepository;
import com.odontorisas.service.subscription.SubscriptionViews.AnnulmentView;
import com.odontorisas.service.subscription.SubscriptionViews.Detail;
import com.odontorisas.service.subscription.SubscriptionViews.PeriodView;
import com.odontorisas.service.subscription.SubscriptionViews.PlanView;
import com.odontorisas.service.subscription.SubscriptionViews.Status;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lee los periodos de una clínica y calcula su situación de hoy. Lo comparten el lado de la clínica y el de la
 * plataforma para que ambos vean lo mismo. Corre dentro de la transacción de quien lo llama.
 */
@Component
class SubscriptionReader {

    private final SubscriptionPeriodRepository periods;
    private final SubscriptionPeriodAnnulmentRepository annulments;
    private final SubscriptionPlanRepository plans;
    private final UserRepository users;
    private final PeruToday today;

    SubscriptionReader(SubscriptionPeriodRepository periods, SubscriptionPeriodAnnulmentRepository annulments,
                       SubscriptionPlanRepository plans, UserRepository users, PeruToday today) {
        this.periods = periods;
        this.annulments = annulments;
        this.plans = plans;
        this.users = users;
        this.today = today;
    }

    /** Los periodos de una clínica, del más reciente al más antiguo, y sus anulaciones por periodo. */
    record Ledger(LocalDate trialEndsOn, List<SubscriptionPeriod> periods,
                  Map<Long, SubscriptionPeriodAnnulment> annulments) {

        /** Último periodo sin anular, o {@code null}: el más reciente es también el que termina después. */
        SubscriptionPeriod last() {
            return periods.stream().filter(p -> !annulments.containsKey(p.getId())).findFirst().orElse(null);
        }

        LocalDate coveredUntil() {
            SubscriptionPeriod last = last();
            return SubscriptionPolicy.coveredUntil(trialEndsOn, last == null ? null : last.getCoversUntil());
        }

        SubscriptionState stateOn(LocalDate day) {
            return SubscriptionPolicy.stateOn(day, trialEndsOn, coveredUntil());
        }

        /**
         * Código del plan que rige ese día: el del periodo que lo cubre o, vencida la cobertura, el del último. En la
         * prueba, y en la cortesía que la prolonga, {@code null}: rigen todos los módulos (D8).
         */
        String planCodeOn(LocalDate day) {
            if (stateOn(day) == SubscriptionState.TRIAL) {
                return null;
            }
            return periods.stream()
                .filter(p -> !annulments.containsKey(p.getId()))
                .filter(p -> !day.isBefore(p.getCoversFrom()) && !day.isAfter(p.getCoversUntil()))
                .findFirst()
                .or(() -> Optional.ofNullable(last()))
                .map(SubscriptionPeriod::getPlanCode)
                .orElse(null);
        }
    }

    Ledger ledger(Organization organization) {
        return new Ledger(organization.getTrialEndsOn(),
            periods.findByOrganizationIdOrderByIdDesc(organization.getId()),
            annulments.findByOrganizationId(organization.getId()).stream()
                .collect(Collectors.toMap(SubscriptionPeriodAnnulment::getPeriodId, Function.identity())));
    }

    Status status(Ledger ledger) {
        LocalDate day = today.date();
        LocalDate coveredUntil = ledger.coveredUntil();
        String planCode = ledger.planCodeOn(day);
        return new Status(ledger.stateOn(day), ledger.trialEndsOn(), coveredUntil,
            SubscriptionPolicy.readOnlyFrom(coveredUntil), ChronoUnit.DAYS.between(day, coveredUntil),
            SubscriptionPolicy.expiresSoon(day, coveredUntil), planCode, planName(planCode));
    }

    Detail detail(Ledger ledger) {
        Map<Long, String> names = users.findAllById(ledger.periods().stream()
                .map(SubscriptionPeriod::getRegisteredByUserId).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(User::getId, SubscriptionReader::displayName));
        return new Detail(status(ledger), ledger.periods().stream()
            .map(p -> view(p, ledger.annulments().get(p.getId()), names.get(p.getRegisteredByUserId()))).toList());
    }

    PeriodView view(SubscriptionPeriod period, SubscriptionPeriodAnnulment annulment) {
        return view(period, annulment, users.findById(period.getRegisteredByUserId())
            .map(SubscriptionReader::displayName).orElse(null));
    }

    private PeriodView view(SubscriptionPeriod p, SubscriptionPeriodAnnulment annulment, String registeredByName) {
        return new PeriodView(p.getId(), p.getKind(), p.getPlanCode(), planName(p.getPlanCode()), p.getCoversFrom(),
            p.getCoversUntil(), p.getAmount(), p.getMonths(), p.getTransferredOn(), p.getOperationNumber(),
            p.getReason(), p.getRegisteredAt(), registeredByName,
            annulment == null ? null : new AnnulmentView(annulment.getReason(), annulment.getAnnulledAt()));
    }

    Set<PlanModule> modules(Ledger ledger) {
        String planCode = ledger.planCodeOn(today.date());
        if (planCode == null) {
            return EnumSet.allOf(PlanModule.class);
        }
        return plans.findById(planCode).map(SubscriptionPlan::getModules).map(Set::copyOf).orElseThrow();
    }

    List<PlanView> plans() {
        return plans.findAllByOrderByCode().stream().map(SubscriptionReader::planView).toList();
    }

    static PlanView planView(SubscriptionPlan plan) {
        return new PlanView(plan.getCode(), plan.getName(), plan.getListPrice(), plan.isActive(),
            Set.copyOf(Objects.requireNonNullElse(plan.getModules(), Set.of())));
    }

    private String planName(String code) {
        return code == null ? null : plans.findById(code).map(SubscriptionPlan::getName).orElse(null);
    }

    private static String displayName(User user) {
        return user.getFullName() == null || user.getFullName().isBlank() ? user.getEmail() : user.getFullName();
    }
}
