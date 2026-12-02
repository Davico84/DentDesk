package com.odontorisas.treatmentplan;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Garantías de {@code treatment_plan}, {@code treatment_plan_block}, {@code treatment_plan_item} y
 * {@code treatment.plan_item_id} que viven en la base (add-treatment-plans design.md D1, D2, D4; V35), con SQL crudo.
 *
 * <p>Las restricciones y triggers se prueban por la conexión owner (salta RLS y permisos, no los CHECK, FK ni
 * triggers); RLS y permisos, por el rol de aplicación. El plan y su bloque 1 se crean en una sola sentencia: el
 * constraint trigger diferido exige los dos al commit.
 */
@SpringBootTest
class TreatmentPlanDatabaseIT extends AbstractTenantAwareIntegrationTest {

    private long orgA;
    private long orgB;
    private long user;
    private long patientA;
    private long otherPatientA;
    private long patientB;
    private long procedureA;
    private long otherProcedureA;
    private long procedureB;

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            // TRUNCATE no dispara los triggers de fila: es la única limpieza de lo que no se borra.
            s.execute("TRUNCATE treatment_annulment, treatment, treatment_plan_item, treatment_plan_block, treatment_plan, "
                + "treatment_procedure, consultation_note, patients RESTART IDENTITY CASCADE");
            String suffix = UUID.randomUUID().toString();
            orgA = id(s, "INSERT INTO organizations (name, slug) VALUES ('A', 'tp-a-" + suffix + "') RETURNING id");
            orgB = id(s, "INSERT INTO organizations (name, slug) VALUES ('B', 'tp-b-" + suffix + "') RETURNING id");
            user = id(s, "INSERT INTO users (email, password_hash) VALUES ('tp-" + suffix + "@test.local', 'x') RETURNING id");
            patientA = id(s, patient(orgA));
            otherPatientA = id(s, patient(orgA));
            patientB = id(s, patient(orgB));
            procedureA = id(s, procedure(orgA, "Obturación simple"));
            otherProcedureA = id(s, procedure(orgA, "Profilaxis"));
            procedureB = id(s, procedure(orgB, "Obturación simple"));
        }
    }

    // ---- helpers ----

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private String patient(long org) {
        return "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) VALUES ("
            + org + ", 'Paciente', '1990-01-01', 'ACTIVE', " + user + ", " + user + ") RETURNING id";
    }

    private String procedure(long org, String name) {
        return "INSERT INTO treatment_procedure (organization_id, name, price, created_by, updated_by) VALUES (" + org
            + ", '" + name + "', 80.00, " + user + ", " + user + ") RETURNING id";
    }

    /** Plan en BORRADOR con su bloque 1, en una sola sentencia (una transacción). Devuelve el id del plan. */
    private String newPlan(long org, long patient) {
        return "WITH p AS (INSERT INTO treatment_plan (organization_id, patient_id, created_by, updated_by) VALUES ("
            + org + ", " + patient + ", " + user + ", " + user + ") RETURNING id) "
            + "INSERT INTO treatment_plan_block (organization_id, plan_id, number, created_by, updated_by) "
            + "SELECT " + org + ", p.id, 1, " + user + ", " + user + " FROM p RETURNING plan_id";
    }

    private String item(long org, long block, long procedure, String kind, String teeth, String surfaces) {
        return "INSERT INTO treatment_plan_item (organization_id, block_id, procedure_id, procedure_name, price, "
            + "location_kind, teeth, surfaces, position, created_by, updated_by) VALUES (" + org + ", " + block + ", "
            + procedure + ", 'Obturación simple', 70.00, '" + kind + "', " + teeth + ", " + surfaces + ", 0, " + user
            + ", " + user + ")";
    }

    private long owner(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, sql + (sql.contains("RETURNING") ? "" : " RETURNING id"));
        }
    }

    /** Ejecuta varias sentencias como owner en una sola transacción. */
    private void tx(String... sqls) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            owner.setAutoCommit(false);
            try {
                for (String sql : sqls) {
                    s.execute(sql);
                }
                owner.commit();
            } catch (SQLException e) {
                owner.rollback();
                throw e;
            }
        }
    }

    private long block1(long plan) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, "SELECT id FROM treatment_plan_block WHERE plan_id = " + plan + " AND number = 1");
        }
    }

    private String planStatus(long plan, String status) {
        return "UPDATE treatment_plan SET status = '" + status + "' WHERE id = " + plan;
    }

    private String present(long block) {
        return "UPDATE treatment_plan_block SET status = 'PRESENTADO', presented_at = now(), presented_by = " + user
            + " WHERE id = " + block;
    }

    private String accept(long block) {
        return "UPDATE treatment_plan_block SET status = 'ACEPTADO', accepted_at = now(), accepted_by = " + user
            + ", signer_full_name = 'Dra. Prueba', signer_cop_number = '12345', signer_licensed_until = current_date, "
            + "approved_amount = 70.00 WHERE id = " + block;
    }

    private String close(long plan, String status, String reason) {
        return "UPDATE treatment_plan SET status = '" + status + "', closed_at = now(), closed_by = " + user
            + ", close_reason = " + reason + " WHERE id = " + plan;
    }

    /** Plan aceptado con un ítem; devuelve {plan, bloque, ítem}. */
    private long[] acceptedPlan(long org, long patient, long procedure) throws SQLException {
        long plan = owner(newPlan(org, patient));
        long block = block1(plan);
        long item = owner(item(org, block, procedure, "TOOTH", "'{16}'", "'{M}'"));
        tx(present(block), planStatus(plan, "PRESENTADO"));
        tx(accept(block), planStatus(plan, "ACEPTADO"));
        return new long[] {plan, block, item};
    }

    private String treatment(long org, long patient, long procedure, long item) {
        return "INSERT INTO treatment (organization_id, patient_id, procedure_id, procedure_name, price, performed_on, "
            + "location_kind, teeth, surfaces, plan_item_id, signed_by_user_id, signer_full_name, signer_cop_number, "
            + "signer_licensed_until, registered_at, created_by, updated_by) VALUES (" + org + ", " + patient + ", "
            + procedure + ", 'Obturación simple', 70.00, current_date, 'TOOTH', '{16}', '{M}', " + item + ", " + user
            + ", 'Dra. Prueba', '12345', current_date, now(), " + user + ", " + user + ")";
    }

    private void annul(long org, long treatmentId) throws SQLException {
        owner("INSERT INTO treatment_annulment (organization_id, treatment_id, reason, signed_by_user_id, "
            + "signer_full_name, signer_cop_number, signer_licensed_until, annulled_at, created_by, updated_by) VALUES ("
            + org + ", " + treatmentId + ", 'pieza equivocada', " + user + ", 'Dra. Prueba', '12345', current_date, now(), "
            + user + ", " + user + ")");
    }

    private static void assertState(Throwable e, String sqlState) {
        assertThat(e).isInstanceOf(SQLException.class);
        assertThat(((SQLException) e).getSQLState()).isEqualTo(sqlState);
    }

    private void ownerRejects(String sqlState, String... sqls) {
        assertThatThrownBy(() -> tx(sqls)).satisfies(e -> assertState(e, sqlState));
    }

    @FunctionalInterface
    private interface SqlWork {
        void run(Statement s) throws SQLException;
    }

    private void asApp(long org, SqlWork work) throws SQLException {
        try (Connection app = appConnection(); Statement s = app.createStatement()) {
            app.setAutoCommit(false);
            try {
                s.execute("SET LOCAL app.organization_id = '" + org + "'");
                work.run(s);
                app.commit();
            } catch (SQLException e) {
                app.rollback();
                throw e;
            }
        }
    }

    private long count(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, sql);
        }
    }

    // ---- 1.3 aislamiento e invariantes ----

    @Test
    void each_clinic_only_sees_its_own_plans_blocks_and_items() throws SQLException {
        acceptedPlan(orgA, patientA, procedureA);
        acceptedPlan(orgB, patientB, procedureB);

        long[] seen = new long[3];
        asApp(orgA, s -> {
            seen[0] = id(s, "SELECT count(*) FROM treatment_plan");
            seen[1] = id(s, "SELECT count(*) FROM treatment_plan_block");
            seen[2] = id(s, "SELECT count(*) FROM treatment_plan_item");
        });
        assertThat(seen).containsExactly(1, 1, 1);
    }

    @Test
    void the_app_role_cannot_insert_a_plan_of_another_clinic() {
        assertThatThrownBy(() -> asApp(orgA, s -> s.execute(newPlan(orgB, patientB))))
            .satisfies(e -> assertState(e, "42501"));
    }

    @Test
    void composite_keys_reject_references_to_another_clinic() throws SQLException {
        ownerRejects("23503", newPlan(orgA, patientB));
        long block = block1(owner(newPlan(orgA, patientA)));
        ownerRejects("23503", item(orgA, block, procedureB, "GENERAL", "'{}'", "'{}'"));
        long[] planB = acceptedPlan(orgB, patientB, procedureB);
        // El trigger BEFORE INSERT de V35 corre antes que la FK compuesta: cualquiera de las dos barreras lo rechaza.
        assertThatThrownBy(() -> tx(treatment(orgA, patientA, procedureA, planB[2])))
            .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isIn("23503", "55000"));
    }

    @Test
    void a_patient_has_at_most_one_live_plan() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));

        ownerRejects("23505", newPlan(orgA, patientA));
        tx(close(plan, "ANULADO", "NULL"), "UPDATE treatment_plan_block SET status = 'ANULADO' WHERE plan_id = " + plan);
        owner(newPlan(orgA, patientA));
    }

    @Test
    void state_coherence_checks_reject_incomplete_rows() throws SQLException {
        long[] plan = acceptedPlan(orgA, patientA, procedureA);

        ownerRejects("23514", close(plan[0], "ABANDONADO", "NULL"));
        ownerRejects("23514", close(plan[0], "ABANDONADO", "'   '"));
        long draft = block1(owner(newPlan(orgA, otherPatientA)));
        ownerRejects("23514", "UPDATE treatment_plan_block SET status = 'PRESENTADO' WHERE id = " + draft);
    }

    @Test
    void the_app_role_cannot_delete_plans_or_blocks() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));
        long block = block1(plan);

        assertThatThrownBy(() -> asApp(orgA, s -> s.execute("DELETE FROM treatment_plan WHERE id = " + plan)))
            .satisfies(e -> assertState(e, "42501"));
        assertThatThrownBy(() -> asApp(orgA, s -> s.execute("DELETE FROM treatment_plan_block WHERE id = " + block)))
            .satisfies(e -> assertState(e, "42501"));
    }

    // ---- 1.4 matriz de transiciones ----

    @Test
    void creating_a_plan_with_its_block_in_one_transaction_passes_and_without_it_fails_at_commit() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));
        assertThat(count("SELECT count(*) FROM treatment_plan_block WHERE plan_id = " + plan)).isEqualTo(1);

        ownerRejects("55000", "INSERT INTO treatment_plan (organization_id, patient_id, created_by, updated_by) VALUES ("
            + orgA + ", " + otherPatientA + ", " + user + ", " + user + ")");
    }

    @Test
    void the_admitted_transitions_pass() throws SQLException {
        long[] finalized = acceptedPlan(orgA, patientA, procedureA);
        tx(close(finalized[0], "FINALIZADO", "NULL"));
        assertThat(count("SELECT count(*) FROM treatment_plan_block WHERE id = " + finalized[1]
            + " AND status = 'ACEPTADO'")).isEqualTo(1);

        long[] abandoned = acceptedPlan(orgA, otherPatientA, procedureA);
        tx(close(abandoned[0], "ABANDONADO", "'el paciente no volvió'"));

        long annulledPresented = owner(newPlan(orgB, patientB));
        long blockB = block1(annulledPresented);
        owner(item(orgB, blockB, procedureB, "GENERAL", "'{}'", "'{}'"));
        tx(present(blockB), planStatus(annulledPresented, "PRESENTADO"));
        tx(close(annulledPresented, "ANULADO", "'lo pensará'"),
            "UPDATE treatment_plan_block SET status = 'ANULADO' WHERE id = " + blockB);
    }

    @Test
    void the_transitions_outside_the_matrix_fail() throws SQLException {
        long draft = owner(newPlan(orgA, patientA));
        long draftBlock = block1(draft);
        ownerRejects("55000", accept(draftBlock), planStatus(draft, "ACEPTADO"));
        ownerRejects("55000", close(draft, "ABANDONADO", "'x'"));

        long presented = owner(newPlan(orgA, otherPatientA));
        long presentedBlock = block1(presented);
        owner(item(orgA, presentedBlock, procedureA, "GENERAL", "'{}'", "'{}'"));
        tx(present(presentedBlock), planStatus(presented, "PRESENTADO"));
        ownerRejects("55000", close(presented, "FINALIZADO", "NULL"));
        ownerRejects("55000", close(presented, "ABANDONADO", "'x'"));

        long[] abandoned = acceptedPlan(orgB, patientB, procedureB);
        tx(close(abandoned[0], "ABANDONADO", "'x'"));
        ownerRejects("55000", "UPDATE treatment_plan SET status = 'ACEPTADO', closed_at = NULL, closed_by = NULL WHERE id = "
            + abandoned[0]);
        ownerRejects("55000", "UPDATE treatment_plan SET close_reason = 'otro' WHERE id = " + abandoned[0]);
    }

    @Test
    void changing_the_plan_without_its_block_fails_at_commit() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));
        long block = block1(plan);
        owner(item(orgA, block, procedureA, "GENERAL", "'{}'", "'{}'"));

        ownerRejects("55000", planStatus(plan, "PRESENTADO"));
        ownerRejects("55000", present(block));
        ownerRejects("55000", close(plan, "ANULADO", "NULL"));
    }

    @Test
    void what_a_presented_or_accepted_block_fixed_does_not_change() throws SQLException {
        long[] plan = acceptedPlan(orgA, patientA, procedureA);

        ownerRejects("55000", "UPDATE treatment_plan_block SET approved_amount = 1 WHERE id = " + plan[1]);
        ownerRejects("55000", "UPDATE treatment_plan_block SET signer_cop_number = '99999' WHERE id = " + plan[1]);
        ownerRejects("55000", "UPDATE treatment_plan_block SET presented_at = now() - interval '1 day' WHERE id = "
            + plan[1]);
        ownerRejects("55000", "UPDATE treatment_plan_block SET number = 2 WHERE id = " + plan[1]);

        long presented = owner(newPlan(orgA, otherPatientA));
        long presentedBlock = block1(presented);
        owner(item(orgA, presentedBlock, procedureA, "GENERAL", "'{}'", "'{}'"));
        tx(present(presentedBlock), planStatus(presented, "PRESENTADO"));
        ownerRejects("55000", "UPDATE treatment_plan_block SET presented_by = NULL, presented_at = NULL WHERE id = "
            + presentedBlock);
    }

    @Test
    void a_draft_annulled_without_presenting_carries_no_presentation_data() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));
        long block = block1(plan);

        ownerRejects("55000", close(plan, "ANULADO", "NULL"),
            "UPDATE treatment_plan_block SET status = 'ANULADO', presented_at = now(), presented_by = " + user
                + " WHERE id = " + block);
        tx(close(plan, "ANULADO", "NULL"), "UPDATE treatment_plan_block SET status = 'ANULADO' WHERE id = " + block);
    }

    // ---- 1.5 ítems ----

    @Test
    void items_change_freely_in_a_draft_and_never_after_presenting() throws SQLException {
        long plan = owner(newPlan(orgA, patientA));
        long block = block1(plan);
        long[] items = new long[2];
        asApp(orgA, s -> {
            items[0] = id(s, item(orgA, block, procedureA, "GENERAL", "'{}'", "'{}'") + " RETURNING id");
            items[1] = id(s, item(orgA, block, procedureA, "TOOTH", "'{16}'", "'{M,O}'") + " RETURNING id");
            s.execute("UPDATE treatment_plan_item SET price = 60 WHERE id = " + items[0]);
            s.execute("DELETE FROM treatment_plan_item WHERE id = " + items[1]);
        });
        assertThat(count("SELECT count(*) FROM treatment_plan_item WHERE block_id = " + block)).isEqualTo(1);

        tx(present(block), planStatus(plan, "PRESENTADO"));
        ownerRejects("55000", item(orgA, block, procedureA, "GENERAL", "'{}'", "'{}'"));
        ownerRejects("55000", "UPDATE treatment_plan_item SET price = 1 WHERE id = " + items[0]);
        ownerRejects("55000", "DELETE FROM treatment_plan_item WHERE id = " + items[0]);
    }

    // ---- 1.6 un tratamiento sin anular por ítem ----

    @Test
    void a_second_active_treatment_for_the_same_item_is_rejected_until_the_first_is_annulled() throws SQLException {
        long[] plan = acceptedPlan(orgA, patientA, procedureA);
        long first = owner(treatment(orgA, patientA, procedureA, plan[2]));

        ownerRejects("55000", treatment(orgA, patientA, procedureA, plan[2]));
        annul(orgA, first);
        owner(treatment(orgA, patientA, procedureA, plan[2]));
    }

    @Test
    void the_item_must_be_of_an_accepted_plan_of_the_same_patient_and_procedure() throws SQLException {
        long draft = owner(newPlan(orgA, otherPatientA));
        long draftItem = owner(item(orgA, block1(draft), procedureA, "GENERAL", "'{}'", "'{}'"));
        ownerRejects("55000", treatment(orgA, otherPatientA, procedureA, draftItem));

        long[] plan = acceptedPlan(orgA, patientA, procedureA);
        ownerRejects("55000", treatment(orgA, patientA, otherProcedureA, plan[2]));
        ownerRejects("55000", treatment(orgA, otherPatientA, procedureA, plan[2]));
    }

    @Test
    void two_simultaneous_direct_inserts_for_the_same_item_leave_one() throws Exception {
        long[] plan = acceptedPlan(orgA, patientA, procedureA);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Throwable>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        asApp(orgA, s -> s.execute(treatment(orgA, patientA, procedureA, plan[2])));
                        return (Throwable) null;
                    } catch (SQLException e) {
                        return e;
                    }
                }));
            }
            start.countDown();
            List<Throwable> outcomes = new ArrayList<>();
            for (Future<Throwable> f : results) {
                outcomes.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
            assertThat(outcomes).filteredOn(e -> e != null).singleElement().satisfies(e -> assertState(e, "55000"));
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("SELECT count(*) FROM treatment WHERE plan_item_id = " + plan[2])).isEqualTo(1);
    }

    // ---- 1.7 adendas sin migración ----

    @Test
    void an_addendum_block_fits_the_model_without_migration() throws SQLException {
        long[] plan = acceptedPlan(orgA, patientA, procedureA);
        long addendum = owner("INSERT INTO treatment_plan_block (organization_id, plan_id, number, created_by, updated_by) "
            + "VALUES (" + orgA + ", " + plan[0] + ", 2, " + user + ", " + user + ")");
        owner(item(orgA, addendum, procedureA, "TOOTH", "'{17}'", "'{}'"));
        tx(present(addendum));
        tx(accept(addendum).replace("approved_amount = 70.00", "approved_amount = 120.00"));

        assertThat(count("SELECT sum(approved_amount)::bigint FROM treatment_plan_block WHERE plan_id = " + plan[0]
            + " AND status = 'ACEPTADO'")).isEqualTo(190);
        assertThat(count("SELECT count(*) FROM treatment_plan_block WHERE id = " + plan[1]
            + " AND status = 'ACEPTADO' AND approved_amount = 70.00")).isEqualTo(1);
    }
}
