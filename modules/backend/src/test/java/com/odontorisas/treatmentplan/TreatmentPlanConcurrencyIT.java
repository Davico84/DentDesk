package com.odontorisas.treatmentplan;

import com.odontorisas.common.TreatmentLocation;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.consultationnote.AbstractConsultationNoteIT;
import com.odontorisas.persistence.repository.TreatmentPlanRepository;
import com.odontorisas.persistence.repository.TreatmentRepository;
import com.odontorisas.service.treatment.TreatmentService;
import com.odontorisas.service.treatment.TreatmentService.RegisterData;
import com.odontorisas.service.treatmentplan.PlanAlreadyLiveException;
import com.odontorisas.service.treatmentplan.PlanItemAlreadyRealizedException;
import com.odontorisas.service.treatmentplan.PlanTransitionNotAllowedException;
import com.odontorisas.service.treatmentplan.TreatmentPlanService;
import com.odontorisas.service.treatmentplan.TreatmentPlanService.ItemData;
import com.odontorisas.service.treatmentplan.TreatmentPlanService.PlanView;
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
 * Carreras del plan con hilos reales contra PostgreSQL (add-treatment-plans tareas 2.3, 2.4 y 3.1). Cada carrera con su
 * pool propio (nunca {@code supplyAsync} sin executor: en CI hay un solo hilo común).
 */
@SpringBootTest
class TreatmentPlanConcurrencyIT extends AbstractConsultationNoteIT {

    @Autowired
    TreatmentPlanService planService;

    @Autowired
    TreatmentService treatmentService;

    @Autowired
    TreatmentPlanRepository planRepository;

    @Autowired
    TreatmentRepository treatmentRepository;

    private long patient;
    private long procedure;

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute("TRUNCATE treatment_annulment, treatment, treatment_plan_item, treatment_plan_block, treatment_plan "
                + "RESTART IDENTITY CASCADE");
            try (ResultSet rs = s.executeQuery("INSERT INTO treatment_procedure (organization_id, name, price, created_by, "
                    + "updated_by) VALUES (" + org + ", 'Profilaxis " + System.nanoTime() + "', 50, " + someUser + ", "
                    + someUser + ") RETURNING id")) {
                rs.next();
                procedure = rs.getLong(1);
            }
        }
        patient = aPatientWithSealedHistory();
    }

    private static final TreatmentLocation GENERAL = new TreatmentLocation(TreatmentLocationKind.GENERAL, null, null);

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

    private List<Throwable> race(Callable<?> first, Callable<?> second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Throwable>> futures = List.of(inThread(pool, start, first), inThread(pool, start, second));
            start.countDown();
            List<Throwable> outcomes = new ArrayList<>();
            for (Future<Throwable> f : futures) {
                outcomes.add(f.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private PlanView presentedPlan() {
        PlanView plan = planService.create(patient, null);
        planService.addItem(patient, plan.id(), new ItemData(procedure, GENERAL, null));
        return planService.present(patient, plan.id());
    }

    @Test
    void two_simultaneous_creations_leave_one_live_plan() throws Exception {
        List<Throwable> outcomes = race(() -> planService.create(patient, null), () -> planService.create(patient, null));

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement().isInstanceOf(PlanAlreadyLiveException.class);
        long winner;
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT id FROM treatment_plan WHERE patient_id = " + patient)) {
            assertThat(rs.next()).isTrue();
            winner = rs.getLong(1);
            assertThat(rs.next()).as("un solo plan").isFalse();
        }
        // Aun perdiendo la carrera, el 409 identifica el plan vivo (design.md D1).
        PlanAlreadyLiveException loser = (PlanAlreadyLiveException) outcomes.stream().filter(e -> e != null)
            .findFirst().orElseThrow();
        assertThat(loser.getProperties()).containsEntry("currentPlanId", winner);
    }

    @Test
    void accepting_and_annulling_at_once_apply_only_one() throws Exception {
        long plan = presentedPlan().id();

        List<Throwable> outcomes = race(() -> planService.accept(patient, plan), () -> planService.annul(patient, plan, null));

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement()
            .isInstanceOf(PlanTransitionNotAllowedException.class);
        assertThat(planRepository.findById(plan).orElseThrow().getStatus())
            .isIn(TreatmentPlanStatus.ACEPTADO, TreatmentPlanStatus.ANULADO);
    }

    @Test
    void two_simultaneous_realizations_of_the_same_item_link_only_one() throws Exception {
        long plan = presentedPlan().id();
        long item = planService.accept(patient, plan).blocks().get(0).items().get(0).id();
        RegisterData data = new RegisterData(procedure, LocalDate.now(ZoneId.of("America/Lima")), GENERAL, null, null, null,
            item);

        List<Throwable> outcomes = race(() -> treatmentService.register(patient, data),
            () -> treatmentService.register(patient, data));

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement()
            .isInstanceOf(PlanItemAlreadyRealizedException.class);
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT count(*) FROM treatment WHERE plan_item_id = " + item)) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }
}
