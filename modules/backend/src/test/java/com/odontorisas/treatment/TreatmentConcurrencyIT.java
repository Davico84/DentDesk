package com.odontorisas.treatment;

import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.consultationnote.AbstractConsultationNoteIT;
import com.odontorisas.persistence.repository.TreatmentAnnulmentRepository;
import com.odontorisas.persistence.repository.TreatmentRepository;
import com.odontorisas.service.staff.ClinicalCapacityRequiredException;
import com.odontorisas.service.treatment.TreatmentAlreadyAnnulledException;
import com.odontorisas.service.treatment.TreatmentLocation;
import com.odontorisas.service.treatment.TreatmentService;
import com.odontorisas.service.treatment.TreatmentService.RegisterData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Carreras de tratamientos con hilos reales contra PostgreSQL (add-treatments tarea 3.7). Cada carrera con su pool
 * propio (nunca {@code supplyAsync} sin executor: en CI hay un solo hilo común).
 */
@SpringBootTest
class TreatmentConcurrencyIT extends AbstractConsultationNoteIT {

    @Autowired
    TreatmentService treatmentService;

    @Autowired
    TreatmentRepository treatmentRepository;

    @Autowired
    TreatmentAnnulmentRepository annulmentRepository;

    private long admin;
    private long patient;
    private long procedure;

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            admin = id(s, "INSERT INTO users (email, password_hash, full_name) VALUES ('adm-" + java.util.UUID.randomUUID()
                + "@test.local', 'x', 'Admin') RETURNING id");
            s.execute("INSERT INTO memberships (user_id, organization_id, role, status) VALUES (" + admin + ", " + org
                + ", 'ADMIN', 'ACTIVE')");
            procedure = id(s, "INSERT INTO treatment_procedure (organization_id, name, price, created_by, updated_by) "
                + "VALUES (" + org + ", 'Profilaxis', 50, " + someUser + ", " + someUser + ") RETURNING id");
        }
        patient = aPatientWithSealedHistory();
    }

    private RegisterData general() {
        return new RegisterData(procedure, LocalDate.now(ZoneId.of("America/Lima")),
            new TreatmentLocation(TreatmentLocationKind.GENERAL, null, null), null, null, null);
    }

    /** Corre {@code work} en un hilo propio con la sesión de {@code someUser}; devuelve lo que lanzó o {@code null}. */
    private Future<Throwable> inThread(ExecutorService pool, CountDownLatch start, Callable<?> work) {
        return pool.submit(() -> {
            asUser(someUser);
            try {
                start.await();
                work.call();
                return (Throwable) null;
            } catch (Throwable e) {
                return e;
            } finally {
                clearContext();
            }
        });
    }

    private void awaitSomeoneBlocked() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
                 ResultSet rs = s.executeQuery("SELECT count(*) FROM pg_locks WHERE NOT granted")) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("El servicio nunca quedó esperando el bloqueo");
    }

    @Test
    void two_simultaneous_annulments_leave_exactly_one() throws Exception {
        long treatment = treatmentService.register(patient, general()).id();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Throwable> outcomes = new ArrayList<>();
        try {
            List<Future<Throwable>> annulments = List.of(
                inThread(pool, start, () -> treatmentService.annul(patient, treatment, "primera")),
                inThread(pool, start, () -> treatmentService.annul(patient, treatment, "segunda")));
            start.countDown();
            for (Future<Throwable> annulment : annulments) {
                outcomes.add(annulment.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement()
            .isInstanceOf(TreatmentAlreadyAnnulledException.class);
        assertThat(annulmentRepository.count()).isEqualTo(1);
    }

    @Test
    void a_revocation_committed_first_rejects_the_registration() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try (Connection revocation = ownerConnection(); Statement s = revocation.createStatement()) {
            revocation.setAutoCommit(false);
            s.execute("SELECT set_config('app.user_id', '" + admin + "', true)");
            s.execute("UPDATE memberships SET clinical_capacity_revoked_at = now(), clinical_capacity_revoked_by = "
                + admin + " WHERE user_id = " + someUser + " AND organization_id = " + org);
            Future<Throwable> register = inThread(pool, new CountDownLatch(0),
                () -> treatmentService.register(patient, general()));
            awaitSomeoneBlocked();
            revocation.commit();

            assertThat(register.get(30, TimeUnit.SECONDS))
                .as("lee la membresía FOR SHARE: espera al retiro y lo ve")
                .isInstanceOf(ClinicalCapacityRequiredException.class);
        } finally {
            pool.shutdownNow();
        }
        assertThat(treatmentRepository.count()).isZero();
    }

    @Test
    void a_registration_racing_a_revocation_never_signs_with_a_revoked_capacity() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Throwable registerOutcome;
        try {
            Future<Throwable> register = inThread(pool, start, () -> treatmentService.register(patient, general()));
            Future<?> revoke = pool.submit(() -> {
                start.await();
                try (Connection c = ownerConnection(); Statement s = c.createStatement()) {
                    s.execute("SELECT set_config('app.user_id', '" + admin + "', false); UPDATE memberships SET "
                        + "clinical_capacity_revoked_at = now(), clinical_capacity_revoked_by = " + admin
                        + " WHERE user_id = " + someUser + " AND organization_id = " + org);
                }
                return null;
            });
            start.countDown();
            registerOutcome = register.get(30, TimeUnit.SECONDS);
            revoke.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        if (registerOutcome == null) {
            assertThat(treatmentRepository.count()).as("el registro terminó antes del retiro, con la credencial vigente")
                .isEqualTo(1);
        } else {
            assertThat(registerOutcome).isInstanceOf(ClinicalCapacityRequiredException.class);
            assertThat(treatmentRepository.count()).isZero();
        }
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
