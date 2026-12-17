package com.odontorisas.billing;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import com.odontorisas.common.IdentityContext;
import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.PaymentMethod;
import com.odontorisas.service.billing.CashRegisterService;
import com.odontorisas.service.billing.CashRegisterService.CashPaymentView;
import com.odontorisas.service.billing.CashRegisterService.CashRegisterView;
import com.odontorisas.service.billing.PatientAccountService;
import com.odontorisas.service.billing.PatientAccountService.PaymentData;
import com.odontorisas.service.billing.PatientAccountService.PaymentView;
import com.odontorisas.service.billing.PaymentAlreadyAnnulledException;
import com.odontorisas.service.billing.PaymentAnnulmentForbiddenException;
import com.odontorisas.service.billing.PaymentRequestReusedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lo que depende del día de la clínica y de las carreras (add-patient-billing design.md D3–D5), contra PostgreSQL con el
 * rol de la aplicación y un reloj que el test mueve. Cada carrera con su pool propio.
 */
@SpringBootTest
@Import(PatientAccountServiceIT.MovableClock.class)
class PatientAccountServiceIT extends AbstractTenantAwareIntegrationTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final LocalDate DEC_10 = LocalDate.of(2026, 12, 10);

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

    @Autowired
    PatientAccountService accountService;

    @Autowired
    CashRegisterService cashRegisterService;

    private long org;
    private long admin;
    private long reception;
    private long patient;
    private long otherPatient;

    @BeforeEach
    void seed() throws SQLException {
        clinicTime(DEC_10, 10);
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            String suffix = UUID.randomUUID().toString();
            org = id(s, "INSERT INTO organizations (name, slug) VALUES ('Cuenta', 'acc-" + suffix + "') RETURNING id");
            admin = user(s, "adm-" + suffix, "'Admin'", "ADMIN");
            // Sin nombre, como las cuentas anteriores a pedirlo: el pago guarda el correo.
            reception = user(s, "rec-" + suffix, "''", "MEMBER");
            patient = patient(s);
            otherPatient = patient(s);
        }
        asUser(reception);
    }

    @AfterEach
    void clearContext() {
        IdentityContext.clear();
        OrganizationContext.clear();
    }

    private long user(Statement s, String email, String name, String role) throws SQLException {
        long userId = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('" + email + "@test.local', 'x', "
            + name + ") RETURNING id");
        s.execute("INSERT INTO memberships (user_id, organization_id, role, status) VALUES (" + userId + ", " + org + ", '"
            + role + "', 'ACTIVE')");
        return userId;
    }

    private long patient(Statement s) throws SQLException {
        return id(s, "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) VALUES ("
            + org + ", 'Paciente', '1990-01-01', 'ACTIVE', " + admin + ", " + admin + ") RETURNING id");
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void clinicTime(LocalDate date, int hour) {
        now = ZonedDateTime.of(date, java.time.LocalTime.of(hour, 0), LIMA).toInstant();
    }

    private void asUser(long userId) {
        IdentityContext.set(userId);
        OrganizationContext.set(org);
    }

    private static PaymentData cash(String amount) {
        return new PaymentData(new BigDecimal(amount), PaymentMethod.CASH, null, UUID.randomUUID());
    }

    private PaymentView pay(String amount) {
        return accountService.register(patient, cash(amount)).payment();
    }

    private BigDecimal balance() {
        return accountService.account(patient).balance();
    }

    // ---- el día de la clínica ----

    @Test
    void a_payment_at_nine_in_the_evening_belongs_to_that_day_in_the_clinic() {
        clinicTime(DEC_10, 21); // en UTC ya es 11 de diciembre

        PaymentView payment = pay("10.00");

        assertThat(payment.paidOn()).isEqualTo(DEC_10);
        assertThat(payment.registeredByName()).startsWith("rec-").endsWith("@test.local");
        assertThat(accountService.annul(patient, payment.id(), "de noche").annulment()).isNotNull();
    }

    @Test
    void the_next_day_whoever_registered_it_can_no_longer_annul_it_but_an_admin_can() {
        clinicTime(DEC_10, 23);
        PaymentView payment = pay("80.00");
        clinicTime(DEC_10.plusDays(1), 0);

        assertThat(accountService.account(patient).payments()).singleElement()
            .satisfies(p -> assertThat(p.annullable()).isFalse());
        assertThatThrownBy(() -> accountService.annul(patient, payment.id(), "tarde"))
            .isInstanceOf(PaymentAnnulmentForbiddenException.class);
        assertThat(balance()).isEqualByComparingTo("-80");

        asUser(admin);
        assertThat(accountService.annul(patient, payment.id(), "corrige").annulment().annulledByName()).isEqualTo("Admin");
        assertThat(balance()).isEqualByComparingTo("0");
    }

    @Test
    void annulling_today_a_payment_of_yesterday_changes_yesterdays_register_and_is_listed_apart_today() {
        PaymentView yesterday = pay("80.00");
        pay("20.00");
        LocalDate dec11 = DEC_10.plusDays(1);
        clinicTime(dec11, 9);
        pay("50.00");
        asUser(admin);
        accountService.annul(patient, yesterday.id(), "monto equivocado");

        CashRegisterView today = cashRegisterService.forDate(null);
        assertThat(today.date()).isEqualTo(dec11);
        assertThat(today.total()).isEqualByComparingTo("50");
        assertThat(today.previousDayAnnulments()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo(yesterday.id());
            assertThat(p.paidOn()).isEqualTo(DEC_10);
            assertThat(p.annulment().reason()).isEqualTo("monto equivocado");
        });

        CashRegisterView before = cashRegisterService.forDate(DEC_10);
        assertThat(before.total()).isEqualByComparingTo("20");
        assertThat(before.payments()).extracting(CashPaymentView::id).contains(yesterday.id());
        assertThat(before.previousDayAnnulments()).isEmpty();
    }

    @Test
    void the_balance_of_a_receipt_does_not_change_afterwards() {
        PaymentView first = pay("30.00");
        pay("20.00");
        accountService.annul(patient, first.id(), "error");

        assertThat(accountService.account(patient).payments()).filteredOn(p -> p.id().equals(first.id()))
            .singleElement().satisfies(p -> assertThat(p.balanceAfter()).isEqualByComparingTo("-30"));
    }

    // ---- carreras ----

    /** Corre los trabajos a la vez, cada uno en su hilo con la sesión de recepción; devuelve lo que lanzó cada uno. */
    private List<Throwable> race(Callable<?>... works) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(works.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Throwable>> running = new ArrayList<>();
            for (Callable<?> work : works) {
                running.add(pool.submit(() -> {
                    asUser(reception);
                    try {
                        start.await();
                        work.call();
                        return (Throwable) null;
                    } catch (Throwable e) {
                        return e;
                    } finally {
                        clearContext();
                    }
                }));
            }
            start.countDown();
            List<Throwable> outcomes = new ArrayList<>();
            for (Future<Throwable> future : running) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void the_same_request_sent_twice_at_once_registers_one_payment() throws Exception {
        PaymentData data = cash("50.00");

        List<Throwable> outcomes = race(() -> accountService.register(patient, data),
            () -> accountService.register(patient, data));

        assertThat(outcomes).containsOnlyNulls();
        assertThat(accountService.account(patient).payments()).hasSize(1);
    }

    @Test
    void the_same_request_id_for_two_patients_at_once_registers_one_payment() throws Exception {
        PaymentData data = cash("50.00");

        List<Throwable> outcomes = race(() -> accountService.register(patient, data),
            () -> accountService.register(otherPatient, data));

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement().isInstanceOf(PaymentRequestReusedException.class);
        assertThat(accountService.account(patient).payments().size()
            + accountService.account(otherPatient).payments().size()).isEqualTo(1);
    }

    @Test
    void two_different_payments_at_once_leave_exact_balances() throws Exception {
        assertThat(race(() -> pay("50.00"), () -> pay("30.00"))).containsOnlyNulls();

        List<PaymentView> payments = accountService.account(patient).payments();
        PaymentView first = payments.getLast();
        PaymentView second = payments.getFirst();
        assertThat(first.balanceAfter()).isEqualByComparingTo(first.amount().negate());
        assertThat(second.balanceAfter()).isEqualByComparingTo("-80");
        assertThat(balance()).isEqualByComparingTo("-80");
    }

    @Test
    void two_annulments_at_once_leave_exactly_one() throws Exception {
        long payment = pay("50.00").id();

        List<Throwable> outcomes = race(() -> accountService.annul(patient, payment, "primera"),
            () -> accountService.annul(patient, payment, "segunda"));

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement().isInstanceOf(PaymentAlreadyAnnulledException.class);
        assertThat(balance()).isEqualByComparingTo("0");
    }

    /** Con otra transacción reteniendo la fila del paciente, las dos operaciones tienen que esperar: van en serie. */
    @Test
    void a_payment_and_an_annulment_wait_for_the_same_patient_lock_and_leave_an_exact_balance() throws Exception {
        long first = pay("50.00").id();
        ExecutorService pool = Executors.newFixedThreadPool(1);
        Future<List<Throwable>> racing;
        try (Connection holder = ownerConnection(); Statement s = holder.createStatement()) {
            holder.setAutoCommit(false);
            s.execute("SELECT 1 FROM patients WHERE id = " + patient + " FOR UPDATE");
            racing = pool.submit(() -> race(() -> pay("30.00"), () -> accountService.annul(patient, first, "error")));
            awaitBlocked(2);
            holder.commit();
            assertThat(racing.get(30, TimeUnit.SECONDS)).containsOnlyNulls();
        } finally {
            pool.shutdownNow();
        }

        PaymentView second = accountService.account(patient).payments().getFirst();
        // −80 si el pago entró primero, −30 si entró después de la anulación: los dos son ciertos al emitirse.
        assertThat(second.balanceAfter().intValueExact()).isIn(-80, -30);
        assertThat(balance()).isEqualByComparingTo("-30");
    }

    private void awaitBlocked(int sessions) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
                if (id(s, "SELECT count(DISTINCT pid) FROM pg_locks WHERE NOT granted") >= sessions) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("El pago y la anulación no quedaron esperando el bloqueo del paciente");
    }
}
