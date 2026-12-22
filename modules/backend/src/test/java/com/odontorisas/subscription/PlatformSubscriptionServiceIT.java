package com.odontorisas.subscription;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import com.odontorisas.common.FieldValidationException;
import com.odontorisas.common.IdentityContext;
import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.PlanModule;
import com.odontorisas.common.SubscriptionPeriodKind;
import com.odontorisas.common.SubscriptionState;
import com.odontorisas.persistence.entity.Organization;
import com.odontorisas.persistence.repository.OrganizationRepository;
import com.odontorisas.service.subscription.OrganizationNotFoundException;
import com.odontorisas.service.subscription.PlatformSubscriptionService;
import com.odontorisas.service.subscription.PlatformSubscriptionService.CourtesyData;
import com.odontorisas.service.subscription.PlatformSubscriptionService.PaymentData;
import com.odontorisas.service.subscription.SubscriptionPeriodAlreadyAnnulledException;
import com.odontorisas.service.subscription.SubscriptionPeriodNotFoundException;
import com.odontorisas.service.subscription.SubscriptionPeriodNotLastException;
import com.odontorisas.service.subscription.SubscriptionRequestReusedException;
import com.odontorisas.service.subscription.SubscriptionService;
import com.odontorisas.service.subscription.SubscriptionViews.Detail;
import com.odontorisas.service.subscription.SubscriptionViews.PeriodView;
import com.odontorisas.service.subscription.SubscriptionViews.RegisteredPeriod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Registrar, otorgar y anular periodos (add-subscriptions D3, D4, D8) con reloj movible y como el rol de la aplicación:
 * la RLS de los periodos está activa. Un test por scenario; las fechas son las de la spec.
 */
@SpringBootTest
@Import(PlatformSubscriptionServiceIT.MovableClock.class)
class PlatformSubscriptionServiceIT extends AbstractTenantAwareIntegrationTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final LocalDate TRIAL_END = LocalDate.of(2027, 3, 30);

    private static volatile Instant now;

    @TestConfiguration
    static class MovableClock {
        @Bean
        @Primary
        Clock movableClock() {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return Clock.fixed(now, zone);
                }

                @Override
                public Instant instant() {
                    return now;
                }
            };
        }
    }

    @Autowired PlatformSubscriptionService platform;
    @Autowired SubscriptionService subscriptions;
    @Autowired OrganizationRepository organizations;

    private long org;
    private long otherOrg;
    private long platformUser;

    @BeforeEach
    void seed() throws SQLException {
        today(LocalDate.of(2027, 3, 10));
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            String suffix = UUID.randomUUID().toString();
            org = organization(s, "svc-a-" + suffix);
            otherOrg = organization(s, "svc-b-" + suffix);
            platformUser = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('svc-" + suffix
                + "@test.local', 'x', 'Plataforma') RETURNING id");
            s.execute("INSERT INTO platform_admins (user_id) VALUES (" + platformUser + ")");
        }
        IdentityContext.set(platformUser);
    }

    @AfterEach
    void clean() throws SQLException {
        IdentityContext.clear();
        OrganizationContext.clear();
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute("DELETE FROM subscription_plan_module");
            s.execute("UPDATE subscription_plan SET list_price = NULL, active = TRUE");
        }
    }

    private static long organization(Statement s, String slug) throws SQLException {
        return id(s, "INSERT INTO organizations (name, slug, trial_ends_on) VALUES ('Clínica', '" + slug + "', DATE '"
            + TRIAL_END + "') RETURNING id");
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private void asOwner(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    private static void today(LocalDate date) {
        at(date, LocalTime.of(10, 0));
    }

    private static void at(LocalDate date, LocalTime time) {
        now = ZonedDateTime.of(date, time, LIMA).toInstant();
    }

    private PaymentData months(int months) {
        return new PaymentData("BASIC", new BigDecimal("120.00"), months, now.atZone(LIMA).toLocalDate(), " 00451287 ",
            UUID.randomUUID());
    }

    private static CourtesyData days(int days) {
        return new CourtesyData(days, " Extensión de la prueba ", UUID.randomUUID());
    }

    private PeriodView pay(int months) {
        return platform.registerPayment(org, months(months)).period();
    }

    private Detail detail() {
        return platform.organization(org).detail();
    }

    private SubscriptionState state() {
        return detail().status().state();
    }

    private boolean hasImages() {
        return subscriptions.hasModule(org, PlanModule.CLINICAL_IMAGES);
    }

    // ---- registrar un pago ----

    @Test
    void a_monthly_payment_keeps_its_data_and_who_registered_it() {
        RegisteredPeriod registered = platform.registerPayment(org, months(1));

        assertThat(registered.created()).isTrue();
        PeriodView period = registered.period();
        assertThat(period.kind()).isEqualTo(SubscriptionPeriodKind.PAYMENT);
        assertThat(period.planName()).isEqualTo("Básico");
        assertThat(period.amount()).isEqualByComparingTo("120.00");
        assertThat(period.operationNumber()).as("sin espacios a los lados").isEqualTo("00451287");
        assertThat(period.registeredByName()).isEqualTo("Plataforma");
        assertThat(period.coversFrom()).as("pagar en la prueba no pierde días").isEqualTo("2027-03-31");
        assertThat(period.coversUntil()).isEqualTo("2027-04-29");
        assertThat(detail().periods()).containsExactly(period);
    }

    @Test
    void a_yearly_payment_covers_twelve_months() throws SQLException {
        asOwner("UPDATE organizations SET trial_ends_on = DATE '2027-03-31' WHERE id = " + org);

        assertThat(pay(12)).satisfies(p -> {
            assertThat(p.coversFrom()).isEqualTo("2027-04-01");
            assertThat(p.coversUntil()).isEqualTo("2028-03-31");
        });
    }

    @Test
    void a_new_list_price_does_not_change_a_registered_payment() {
        platform.setListPrice("BASIC", new BigDecimal("120.00"));
        pay(1);
        platform.setListPrice("BASIC", new BigDecimal("150.00"));

        assertThat(detail().periods().getFirst().amount()).isEqualByComparingTo("120.00");
        assertThat(platform.plans()).filteredOn(p -> p.code().equals("BASIC")).singleElement()
            .satisfies(p -> assertThat(p.listPrice()).isEqualByComparingTo("150.00"));
    }

    /** A las 19:30 de Lima ya es mañana en UTC, la zona del servidor. */
    @Test
    void a_transfer_dated_tomorrow_in_peru_is_rejected_even_if_the_server_is_already_there() {
        LocalDate day = LocalDate.of(2027, 3, 10);
        at(day, LocalTime.of(19, 30));

        assertThatThrownBy(() -> platform.registerPayment(org, new PaymentData("BASIC", BigDecimal.TEN, 1,
            day.plusDays(1), "1", UUID.randomUUID()))).isInstanceOfSatisfying(FieldValidationException.class,
                e -> assertThat(e.getField()).isEqualTo("transferredOn"));
        assertThat(detail().periods()).isEmpty();
        platform.registerPayment(org, new PaymentData("BASIC", BigDecimal.TEN, 1, day, "1", UUID.randomUUID()));
    }

    @Test
    void an_unknown_or_retired_plan_is_rejected() throws SQLException {
        assertThatThrownBy(() -> platform.registerPayment(org, new PaymentData("NADA", BigDecimal.TEN, 1,
            LocalDate.of(2027, 3, 1), "1", UUID.randomUUID()))).isInstanceOf(FieldValidationException.class);
        asOwner("UPDATE subscription_plan SET active = FALSE");
        assertThatThrownBy(() -> pay(1)).isInstanceOf(FieldValidationException.class);
        assertThat(detail().periods()).isEmpty();
    }

    @Test
    void an_unknown_clinic_is_not_found() {
        assertThatThrownBy(() -> platform.registerPayment(-1L, months(1))).isInstanceOf(OrganizationNotFoundException.class);
        assertThatThrownBy(() -> platform.grantCourtesy(-1L, days(1))).isInstanceOf(OrganizationNotFoundException.class);
        assertThatThrownBy(() -> platform.organization(-1L)).isInstanceOf(OrganizationNotFoundException.class);
    }

    // ---- desde cuándo cubre ----

    @Test
    void a_payment_in_grace_continues_from_the_last_covered_day() {
        today(LocalDate.of(2027, 4, 4));
        assertThat(state()).isEqualTo(SubscriptionState.GRACE);

        assertThat(pay(1).coversFrom()).isEqualTo("2027-03-31");
        assertThat(state()).isEqualTo(SubscriptionState.ACTIVE);
    }

    @Test
    void a_payment_in_read_only_covers_from_the_day_it_is_registered_not_transferred() {
        today(LocalDate.of(2027, 4, 20));
        assertThat(state()).isEqualTo(SubscriptionState.READ_ONLY);

        PeriodView period = platform.registerPayment(org, new PaymentData("BASIC", BigDecimal.TEN, 1,
            LocalDate.of(2027, 4, 18), "1", UUID.randomUUID())).period();

        assertThat(period.coversFrom()).isEqualTo("2027-04-20");
        assertThat(period.coversUntil()).isEqualTo("2027-05-19");
        assertThat(state()).isEqualTo(SubscriptionState.ACTIVE);
    }

    // ---- cortesía ----

    @Test
    void a_courtesy_extends_the_trial_with_every_module() {
        PeriodView period = platform.grantCourtesy(org, days(15)).period();

        assertThat(period.coversUntil()).isEqualTo("2027-04-14");
        assertThat(period.reason()).isEqualTo("Extensión de la prueba");
        assertThat(period.planCode()).isNull();
        today(LocalDate.of(2027, 4, 14));
        assertThat(state()).isEqualTo(SubscriptionState.ACTIVE);
        assertThat(hasImages()).isTrue();
        today(LocalDate.of(2027, 4, 25));
        assertThat(state()).isEqualTo(SubscriptionState.READ_ONLY);
        assertThat(hasImages()).as("conserva los de su último periodo").isTrue();
    }

    @Test
    void a_courtesy_to_a_paying_clinic_keeps_its_plan() {
        pay(1);
        PeriodView period = platform.grantCourtesy(org, days(5)).period();

        assertThat(period.planCode()).isEqualTo("BASIC");
        assertThat(period.coversFrom()).isEqualTo("2027-04-30");
        assertThat(period.coversUntil()).isEqualTo("2027-05-04");
        today(LocalDate.of(2027, 5, 2));
        assertThat(hasImages()).isFalse();
    }

    // ---- reintentos ----

    @Test
    void repeating_a_request_returns_the_same_period() {
        PaymentData payment = months(1);
        PeriodView first = platform.registerPayment(org, payment).period();
        RegisteredPeriod again = platform.registerPayment(org, payment);

        assertThat(again.created()).isFalse();
        assertThat(again.period().id()).isEqualTo(first.id());

        CourtesyData courtesy = days(5);
        platform.grantCourtesy(org, courtesy);
        assertThat(platform.grantCourtesy(org, courtesy).created()).isFalse();
        assertThat(detail().periods()).hasSize(2);
    }

    @Test
    void a_request_id_reused_with_other_data_is_rejected() {
        PaymentData p = months(1);
        platform.registerPayment(org, p);

        for (PaymentData other : List.of(
            new PaymentData(p.planCode(), new BigDecimal("121.00"), 1, p.transferredOn(), p.operationNumber(), p.requestId()),
            new PaymentData(p.planCode(), p.amount(), 2, p.transferredOn(), p.operationNumber(), p.requestId()),
            new PaymentData(p.planCode(), p.amount(), 1, p.transferredOn().minusDays(1), p.operationNumber(), p.requestId()),
            new PaymentData(p.planCode(), p.amount(), 1, p.transferredOn(), "otra", p.requestId()))) {
            assertThatThrownBy(() -> platform.registerPayment(org, other)).isInstanceOf(SubscriptionRequestReusedException.class);
        }
        assertThatThrownBy(() -> platform.registerPayment(otherOrg, p)).isInstanceOf(SubscriptionRequestReusedException.class);
        assertThatThrownBy(() -> platform.grantCourtesy(org, new CourtesyData(30, "x", p.requestId())))
            .isInstanceOf(SubscriptionRequestReusedException.class);

        CourtesyData c = days(5);
        platform.grantCourtesy(org, c);
        assertThatThrownBy(() -> platform.grantCourtesy(org, new CourtesyData(6, c.reason(), c.requestId())))
            .isInstanceOf(SubscriptionRequestReusedException.class);
        assertThat(detail().periods()).hasSize(2);
        assertThat(platform.organization(otherOrg).detail().periods()).isEmpty();
    }

    // ---- anular ----

    @Test
    void annulling_the_only_payment_leaves_the_clinic_read_only_and_keeps_the_record() {
        long id = pay(3).id();
        today(LocalDate.of(2027, 4, 19));
        assertThat(state()).isEqualTo(SubscriptionState.ACTIVE);

        PeriodView annulled = platform.annul(org, id, " Pago de otra clínica ");

        assertThat(annulled.annulment().reason()).isEqualTo("Pago de otra clínica");
        assertThat(state()).isEqualTo(SubscriptionState.READ_ONLY);
        assertThat(detail().periods()).singleElement().satisfies(p -> assertThat(p.annulment()).isNotNull());
    }

    @Test
    void only_the_last_active_period_can_be_annulled_and_only_once() {
        long first = pay(1).id();
        long second = pay(1).id();

        assertThatThrownBy(() -> platform.annul(org, first, "x")).isInstanceOf(SubscriptionPeriodNotLastException.class);
        platform.annul(org, second, "x");
        assertThatThrownBy(() -> platform.annul(org, second, "x")).isInstanceOf(SubscriptionPeriodAlreadyAnnulledException.class);
        platform.annul(org, first, "x");

        assertThat(detail().status().coveredUntil()).isEqualTo(TRIAL_END);
        assertThat(pay(1).coversFrom()).as("se vuelve a registrar donde estaba").isEqualTo("2027-03-31");
        assertThatThrownBy(() -> platform.annul(otherOrg, first, "x")).isInstanceOf(SubscriptionPeriodNotFoundException.class);
    }

    // ---- planes y módulos ----

    @Test
    void the_modules_depend_on_the_plan_that_covers_today() throws SQLException {
        pay(1);
        assertThat(hasImages()).as("en prueba, todos, aunque ya haya pagado el Básico").isTrue();
        today(LocalDate.of(2027, 3, 31));
        assertThat(hasImages()).as("Básico no lo incluye").isFalse();

        asOwner("INSERT INTO subscription_plan_module (plan_code, module) VALUES ('BASIC', 'CLINICAL_IMAGES')");
        assertThat(hasImages()).isTrue();
        assertThat(subscriptions.hasModule(org, PlanModule.ELECTRONIC_RECEIPTS)).isFalse();
        today(LocalDate.of(2027, 5, 20));
        assertThat(state()).isEqualTo(SubscriptionState.READ_ONLY);
        assertThat(hasImages()).as("conserva los del último periodo").isTrue();
    }

    @Test
    void the_platform_lists_clinics_by_expiry_and_periods_from_newest() {
        pay(1);
        List<Long> mine = platform.organizations().stream().map(o -> o.organizationId())
            .filter(o -> o == org || o == otherOrg).toList();
        assertThat(mine).containsExactly(otherOrg, org);

        long courtesy = platform.grantCourtesy(org, days(2)).period().id();
        long last = pay(2).id();
        platform.annul(org, last, "x");
        assertThat(detail().periods()).extracting(PeriodView::id).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(detail().periods()).hasSize(3);
        assertThat(detail().periods().get(1).id()).isEqualTo(courtesy);
    }

    // ---- quién ----

    @Test
    void the_service_itself_rejects_anyone_but_the_platform() {
        OrganizationContext.set(org);
        assertDenied();
        OrganizationContext.clear();
        IdentityContext.set(-1L);
        assertDenied();
        IdentityContext.clear();
        assertDenied();
    }

    private void assertDenied() {
        List<Callable<?>> operations = List.of(() -> platform.organizations(), () -> platform.organization(org),
            () -> platform.registerPayment(org, months(1)), () -> platform.grantCourtesy(org, days(1)),
            () -> platform.annul(org, 1L, "x"), () -> platform.plans(),
            () -> platform.setListPrice("BASIC", BigDecimal.TEN));
        for (Callable<?> operation : operations) {
            assertThatThrownBy(operation::call).isInstanceOf(AccessDeniedException.class);
        }
    }

    // ---- la columna la pone la base ----

    @Test
    void the_application_reads_the_trial_the_database_set_and_never_rewrites_it() {
        Organization created = organizations.save(Organization.builder().name("Nueva").slug("gen-" + UUID.randomUUID())
            .type(com.odontorisas.common.OrganizationType.CLINIC).status(com.odontorisas.common.OrganizationStatus.ACTIVE).build());
        assertThat(created.getTrialEndsOn()).isEqualTo(LocalDate.now(LIMA).plusDays(29));

        created.setTrialEndsOn(LocalDate.of(2099, 1, 1));
        created.setName("Renombrada");
        organizations.save(created);

        Organization stored = organizations.findById(created.getId()).orElseThrow();
        assertThat(stored.getName()).isEqualTo("Renombrada");
        assertThat(stored.getTrialEndsOn()).isEqualTo(LocalDate.now(LIMA).plusDays(29));
    }

    // ---- carreras ----

    @Test
    void two_payments_at_once_are_consecutive() throws Exception {
        PaymentData a = months(1);
        PaymentData b = months(1);
        List<Object> results = race(() -> platform.registerPayment(org, a), () -> platform.registerPayment(org, b));

        assertThat(results).allSatisfy(r -> assertThat(r).isInstanceOf(RegisteredPeriod.class));
        assertThat(detail().periods()).extracting(PeriodView::coversFrom)
            .containsExactly(LocalDate.of(2027, 4, 30), LocalDate.of(2027, 3, 31));
    }

    @Test
    void the_same_request_at_once_registers_one_period() throws Exception {
        PaymentData p = months(1);
        List<Object> results = race(() -> platform.registerPayment(org, p), () -> platform.registerPayment(org, p));

        assertThat(results).extracting(r -> ((RegisteredPeriod) r).created()).containsExactlyInAnyOrder(true, false);
        assertThat(detail().periods()).hasSize(1);
    }

    @Test
    void the_same_request_at_once_in_two_clinics_registers_only_one() throws Exception {
        PaymentData p = months(1);
        List<Object> results = race(() -> platform.registerPayment(org, p), () -> platform.registerPayment(otherOrg, p));

        assertThat(results).filteredOn(r -> r instanceof RegisteredPeriod).hasSize(1);
        assertThat(results).filteredOn(r -> r instanceof SubscriptionRequestReusedException).hasSize(1);
        assertThat(detail().periods().size() + platform.organization(otherOrg).detail().periods().size()).isEqualTo(1);
    }

    /** Gane quien gane, no queda un hueco: o se anuló antes de pagar, o el pago dejó de ser anulable el primero. */
    @Test
    void annulling_against_a_new_payment_never_leaves_a_gap() throws Exception {
        long first = pay(1).id();
        race(() -> platform.annul(org, first, "x"), () -> platform.registerPayment(org, months(1)));

        List<PeriodView> active = detail().periods().stream().filter(p -> p.annulment() == null)
            .sorted(Comparator.comparing(PeriodView::coversFrom)).toList();
        LocalDate expected = TRIAL_END.plusDays(1);
        for (PeriodView period : active) {
            assertThat(period.coversFrom()).isEqualTo(expected);
            expected = period.coversUntil().plusDays(1);
        }
        assertThat(active).isNotEmpty();
    }

    /** Pool propio: en CI el común tiene un hilo y las dos tareas irían en fila. Devuelve resultado o excepción. */
    @SafeVarargs
    private List<Object> race(Callable<Object>... works) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(works.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> work : works) {
                futures.add(pool.submit(() -> {
                    IdentityContext.set(platformUser);
                    try {
                        start.await();
                        return work.call();
                    } finally {
                        IdentityContext.clear();
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
