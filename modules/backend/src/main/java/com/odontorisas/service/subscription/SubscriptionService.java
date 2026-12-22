package com.odontorisas.service.subscription;

import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.PlanModule;
import com.odontorisas.common.SubscriptionState;
import com.odontorisas.persistence.entity.Organization;
import com.odontorisas.persistence.repository.OrganizationRepository;
import com.odontorisas.persistence.repository.SubscriptionPeriodRepository;
import com.odontorisas.service.subscription.SubscriptionReader.Ledger;
import com.odontorisas.service.subscription.SubscriptionViews.Access;
import com.odontorisas.service.subscription.SubscriptionViews.ClinicDetail;
import com.odontorisas.service.subscription.SubscriptionViews.PlanView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * La suscripción vista desde la clínica (add-subscriptions D5, D7, D8): solo consulta. La clínica sale siempre del
 * contexto de la sesión. Registrar, anular y fijar precios es de {@link PlatformSubscriptionService}.
 */
@Service
@Transactional(readOnly = true)
public class SubscriptionService {

    private final OrganizationRepository organizations;
    private final SubscriptionPeriodRepository periods;
    private final SubscriptionReader reader;
    private final PeruToday today;

    public SubscriptionService(OrganizationRepository organizations, SubscriptionPeriodRepository periods,
                               SubscriptionReader reader, PeruToday today) {
        this.organizations = organizations;
        this.periods = periods;
        this.reader = reader;
        this.today = today;
    }

    /**
     * Si la clínica está en solo lectura. Corre antes de cada escritura, así que lee lo mínimo; sin caché ni dato en el
     * token, para que el corte y la reactivación valgan desde la siguiente petición (D5).
     */
    public boolean isReadOnly(Long organizationId) {
        // Una organización que no existe no tiene suscripción que vencer: la rechazan los permisos y las FK de cada tabla.
        return organizations.findById(organizationId)
            .map(Organization::getTrialEndsOn)
            .map(trialEndsOn -> {
                LocalDate coveredUntil = SubscriptionPolicy.coveredUntil(trialEndsOn,
                    periods.findLastCoveredDay(organizationId).orElse(null));
                return SubscriptionPolicy.stateOn(today.date(), trialEndsOn, coveredUntil) == SubscriptionState.READ_ONLY;
            })
            .orElse(false);
    }

    public boolean hasModule(Long organizationId, PlanModule module) {
        return reader.modules(reader.ledger(organizations.findById(organizationId).orElseThrow())).contains(module);
    }

    public Access currentAccess() {
        Ledger ledger = reader.ledger(currentOrganization());
        return new Access(ledger.stateOn(today.date()) == SubscriptionState.READ_ONLY, reader.modules(ledger));
    }

    /** Solo para {@code ADMIN} ({@code @PreAuthorize} en el controller). */
    public ClinicDetail currentDetail() {
        return new ClinicDetail(reader.detail(reader.ledger(currentOrganization())),
            reader.plans().stream().filter(PlanView::active).toList());
    }

    private Organization currentOrganization() {
        return organizations.findById(OrganizationContext.get()).orElseThrow();
    }
}
