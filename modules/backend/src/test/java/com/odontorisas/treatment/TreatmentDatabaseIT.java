package com.odontorisas.treatment;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Garantías de {@code treatment_procedure}, {@code treatment} y {@code treatment_annulment} que viven en la
 * base (add-treatments design.md D1, D2; V34), probadas con SQL crudo: lo que una escritura por fuera del
 * servicio tampoco puede romper.
 *
 * <p>Las restricciones se prueban por la conexión owner (salta RLS y los permisos, no los CHECK, las FK ni los
 * triggers); la RLS y los permisos, por el rol de aplicación con {@code app.organization_id} fijado.
 */
@SpringBootTest
class TreatmentDatabaseIT extends AbstractTenantAwareIntegrationTest {

    private long orgA;
    private long orgB;
    private long user;
    private long patientA;
    private long patientB;
    private long procedureA;
    private long procedureB;
    private long noteB;

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            // TRUNCATE no dispara los triggers de fila de V34: es la única limpieza posible de lo que es de solo
            // inserción.
            s.execute("TRUNCATE treatment_annulment, treatment, treatment_procedure, consultation_note, patients "
                + "RESTART IDENTITY CASCADE");
            String suffix = UUID.randomUUID().toString();
            orgA = id(s, "INSERT INTO organizations (name, slug) VALUES ('A', 'tr-a-" + suffix + "') RETURNING id");
            orgB = id(s, "INSERT INTO organizations (name, slug) VALUES ('B', 'tr-b-" + suffix + "') RETURNING id");
            user = id(s, "INSERT INTO users (email, password_hash) VALUES ('tr-" + suffix + "@test.local', 'x') RETURNING id");
            patientA = id(s, patientInsert(orgA));
            patientB = id(s, patientInsert(orgB));
            procedureA = id(s, procedureInsert(orgA, "Obturación simple", "'D2140'") + " RETURNING id");
            procedureB = id(s, procedureInsert(orgB, "Obturación simple", "'D2140'") + " RETURNING id");
            noteB = id(s, "INSERT INTO consultation_note (organization_id, patient_id, attended_at, created_by, updated_by) "
                + "VALUES (" + orgB + ", " + patientB + ", now(), " + user + ", " + user + ") RETURNING id");
        }
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private String patientInsert(long org) {
        return "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) VALUES ("
            + org + ", 'Paciente', '1990-01-01', 'ACTIVE', " + user + ", " + user + ") RETURNING id";
    }

    private String procedureInsert(long org, String name, String code) {
        return "INSERT INTO treatment_procedure (organization_id, name, code, price, created_by, updated_by) VALUES ("
            + org + ", '" + name + "', " + code + ", 80.00, " + user + ", " + user + ")";
    }

    /** Tratamiento válido de la clínica A, con la ubicación y las columnas que se pasen. */
    private String treatment(String kind, String teeth, String surfaces) {
        return treatment(orgA, patientA, procedureA, "NULL", kind, teeth, surfaces, "80.00");
    }

    private String treatment(long org, long patient, long procedure, String note, String kind, String teeth,
                             String surfaces, String price) {
        return "INSERT INTO treatment (organization_id, patient_id, procedure_id, procedure_name, procedure_code, price, "
            + "performed_on, location_kind, teeth, surfaces, consultation_note_id, signed_by_user_id, signer_full_name, "
            + "signer_cop_number, signer_licensed_until, registered_at, created_by, updated_by) VALUES (" + org + ", "
            + patient + ", " + procedure + ", 'Obturación simple', 'D2140', " + price + ", current_date, '" + kind
            + "', " + teeth + ", " + surfaces + ", " + note + ", " + user + ", 'Dra. Prueba', '12345', current_date, "
            + "now(), " + user + ", " + user + ")";
    }

    private String annulment(long org, long treatmentId, String reason) {
        return "INSERT INTO treatment_annulment (organization_id, treatment_id, reason, signed_by_user_id, "
            + "signer_full_name, signer_cop_number, signer_licensed_until, annulled_at, created_by, updated_by) VALUES ("
            + org + ", " + treatmentId + ", " + reason + ", " + user + ", 'Dra. Prueba', '12345', current_date, now(), "
            + user + ", " + user + ")";
    }

    private long insert(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, sql + " RETURNING id");
        }
    }

    private void execute(String sql) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            s.execute(sql);
        }
    }

    private static void assertState(Throwable e, String sqlState) {
        assertThat(e).isInstanceOf(SQLException.class);
        assertThat(((SQLException) e).getSQLState()).isEqualTo(sqlState);
    }

    private void assertOwnerRejects(String sql, String sqlState) {
        assertThatThrownBy(() -> execute(sql)).satisfies(e -> assertState(e, sqlState));
    }

    /** Ejecuta como rol de aplicación en la clínica {@code org}, dentro de una transacción que se revierte. */
    private void asApp(long org, SqlWork work) throws SQLException {
        try (Connection app = appConnection(); Statement s = app.createStatement()) {
            app.setAutoCommit(false);
            try {
                s.execute("SET LOCAL app.organization_id = '" + org + "'");
                work.run(s);
            } finally {
                app.rollback();
            }
        }
    }

    @FunctionalInterface
    private interface SqlWork {
        void run(Statement s) throws SQLException;
    }

    private long countAs(long org, String table) throws SQLException {
        long[] count = new long[1];
        asApp(org, s -> {
            try (ResultSet rs = s.executeQuery("SELECT count(*) FROM " + table)) {
                rs.next();
                count[0] = rs.getLong(1);
            }
        });
        return count[0];
    }

    // ---- 1.3 aislamiento ----

    @Test
    void each_clinic_only_sees_its_own_procedures_treatments_and_annulments() throws SQLException {
        long treatmentA = insert(treatment("GENERAL", "'{}'", "'{}'"));
        insert(annulment(orgA, treatmentA, "'pieza equivocada'"));

        assertThat(countAs(orgA, "treatment_procedure")).isEqualTo(1);
        assertThat(countAs(orgA, "treatment")).isEqualTo(1);
        assertThat(countAs(orgA, "treatment_annulment")).isEqualTo(1);
        assertThat(countAs(orgB, "treatment")).isZero();
        assertThat(countAs(orgB, "treatment_annulment")).isZero();
    }

    @Test
    void the_app_role_cannot_insert_rows_of_another_clinic() {
        assertThatThrownBy(() -> asApp(orgA, s -> s.execute(procedureInsert(orgB, "Profilaxis", "NULL"))))
            .satisfies(e -> assertState(e, "42501"));
    }

    @Test
    void composite_keys_reject_a_patient_procedure_or_note_of_another_clinic() {
        assertOwnerRejects(treatment(orgA, patientB, procedureA, "NULL", "GENERAL", "'{}'", "'{}'", "80.00"), "23503");
        assertOwnerRejects(treatment(orgA, patientA, procedureB, "NULL", "GENERAL", "'{}'", "'{}'", "80.00"), "23503");
        assertOwnerRejects(treatment(orgA, patientA, procedureA, String.valueOf(noteB), "GENERAL", "'{}'", "'{}'",
            "80.00"), "23503");
    }

    @Test
    void an_annulment_cannot_point_to_a_treatment_of_another_clinic() throws SQLException {
        long treatmentA = insert(treatment("GENERAL", "'{}'", "'{}'"));

        assertOwnerRejects(annulment(orgB, treatmentA, "'motivo'"), "23503");
    }

    @Test
    void procedure_name_and_code_are_unique_per_clinic_ignoring_case() {
        assertOwnerRejects(procedureInsert(orgA, "OBTURACIÓN SIMPLE", "NULL"), "23505");
        assertOwnerRejects(procedureInsert(orgA, "Otro nombre", "'d2140'"), "23505");
    }

    @Test
    void procedures_without_code_do_not_collide() throws SQLException {
        execute(procedureInsert(orgA, "Profilaxis", "NULL"));
        execute(procedureInsert(orgA, "Fluorización", "NULL"));
    }

    // ---- 1.4 invariantes ----

    @Test
    void essential_columns_cannot_be_null() {
        assertOwnerRejects("INSERT INTO treatment_procedure (organization_id, name, price, created_by, updated_by) "
            + "VALUES (" + orgA + ", 'Sin precio', NULL, " + user + ", " + user + ")", "23502");
        assertOwnerRejects(treatment("GENERAL", "NULL", "'{}'"), "23502");
        assertOwnerRejects(treatment("GENERAL", "'{}'", "NULL"), "23502");
        assertOwnerRejects(treatment(orgA, patientA, procedureA, "NULL", "GENERAL", "'{}'", "'{}'", "NULL"), "23502");
        assertOwnerRejects(treatment(orgA, patientA, procedureA, "NULL", "GENERAL", "'{}'", "'{}'", "80.00")
            .replace("'GENERAL'", "NULL"), "23502");
    }

    @Test
    void an_empty_code_and_a_negative_price_are_rejected() {
        assertOwnerRejects(procedureInsert(orgA, "Profilaxis", "'  '"), "23514");
        assertOwnerRejects(procedureInsert(orgA, "Profilaxis", "NULL").replace("80.00", "-1"), "23514");
        assertOwnerRejects(treatment(orgA, patientA, procedureA, "NULL", "GENERAL", "'{}'", "'{}'", "-0.01"), "23514");
    }

    @Test
    void the_location_must_match_its_kind() {
        assertOwnerRejects(treatment("GENERAL", "'{16}'", "'{}'"), "23514");
        assertOwnerRejects(treatment("GENERAL", "'{}'", "'{M}'"), "23514");
        assertOwnerRejects(treatment("TOOTH", "'{}'", "'{}'"), "23514");
        assertOwnerRejects(treatment("TOOTH", "'{16,17}'", "'{}'"), "23514");
        assertOwnerRejects(treatment("TOOTH_RANGE", "'{16}'", "'{}'"), "23514");
        assertOwnerRejects(treatment("TOOTH_RANGE", "'{14,15}'", "'{M}'"), "23514");
    }

    @Test
    void teeth_and_surfaces_must_be_valid_distinct_and_not_null() {
        for (String fdi : new String[] {"19", "49", "86", "10", "56"}) {
            assertOwnerRejects(treatment("TOOTH", "'{" + fdi + "}'", "'{}'"), "23514");
        }
        assertOwnerRejects(treatment("TOOTH", "'{16}'", "'{X}'"), "23514");
        assertOwnerRejects(treatment("TOOTH", "'{16}'", "ARRAY['M', NULL]::varchar(1)[]"), "23514");
        assertOwnerRejects(treatment("TOOTH_RANGE", "ARRAY[14, NULL]::smallint[]", "'{}'"), "23514");
        assertOwnerRejects(treatment("TOOTH_RANGE", "'{14,15,14}'", "'{}'"), "23514");
        assertOwnerRejects(treatment("TOOTH", "'{16}'", "'{M,M}'"), "23514");
    }

    @Test
    void valid_locations_are_accepted() throws SQLException {
        insert(treatment("GENERAL", "'{}'", "'{}'"));
        insert(treatment("TOOTH", "'{16}'", "'{M,O}'"));
        insert(treatment("TOOTH", "'{85}'", "'{}'"));
        insert(treatment("TOOTH_RANGE", "'{14,15,16}'", "'{}'"));
    }

    @Test
    void an_annulment_needs_a_reason_and_happens_at_most_once() throws SQLException {
        long treatmentA = insert(treatment("GENERAL", "'{}'", "'{}'"));

        assertOwnerRejects(annulment(orgA, treatmentA, "'   '"), "23514");
        insert(annulment(orgA, treatmentA, "'pieza equivocada'"));
        assertOwnerRejects(annulment(orgA, treatmentA, "'otra vez'"), "23505");
    }

    // ---- 1.5 inmutabilidad (ADR-0014 D4) ----

    @Test
    void the_app_role_cannot_update_or_delete_treatments_annulments_or_procedures() throws SQLException {
        long treatmentA = insert(treatment("TOOTH", "'{16}'", "'{M}'"));
        long annulmentA = insert(annulment(orgA, treatmentA, "'pieza equivocada'"));

        for (String sql : new String[] {
            "UPDATE treatment SET price = 1 WHERE id = " + treatmentA,
            "UPDATE treatment SET teeth = '{17}' WHERE id = " + treatmentA,
            "UPDATE treatment SET signer_cop_number = '99999' WHERE id = " + treatmentA,
            "DELETE FROM treatment WHERE id = " + treatmentA,
            "UPDATE treatment_annulment SET reason = 'otro' WHERE id = " + annulmentA,
            "DELETE FROM treatment_annulment WHERE id = " + annulmentA,
            "DELETE FROM treatment_procedure WHERE id = " + procedureA}) {
            assertThatThrownBy(() -> asApp(orgA, s -> s.execute(sql)))
                .as(sql)
                .satisfies(e -> assertState(e, "42501"));
        }
        assertUnchanged(treatmentA);
    }

    @Test
    void the_trigger_rejects_changes_even_for_the_database_owner() throws SQLException {
        long treatmentA = insert(treatment("TOOTH", "'{16}'", "'{M}'"));
        long annulmentA = insert(annulment(orgA, treatmentA, "'pieza equivocada'"));

        assertOwnerRejects("UPDATE treatment SET price = 1 WHERE id = " + treatmentA, "55000");
        assertOwnerRejects("DELETE FROM treatment WHERE id = " + treatmentA, "55000");
        assertOwnerRejects("UPDATE treatment_annulment SET reason = 'otro' WHERE id = " + annulmentA, "55000");
        assertOwnerRejects("DELETE FROM treatment_annulment WHERE id = " + annulmentA, "55000");
        assertUnchanged(treatmentA);
    }

    @Test
    void the_app_role_can_still_edit_a_procedure() throws SQLException {
        asApp(orgA, s -> assertThat(s.executeUpdate("UPDATE treatment_procedure SET price = 90 WHERE id = "
            + procedureA)).isEqualTo(1));
    }

    private void assertUnchanged(long treatmentId) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement();
             ResultSet rs = s.executeQuery("SELECT price, teeth::text, signer_cop_number FROM treatment WHERE id = "
                 + treatmentId)) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getBigDecimal(1)).isEqualByComparingTo("80.00");
            assertThat(rs.getString(2)).isEqualTo("{16}");
            assertThat(rs.getString(3)).isEqualTo("12345");
        }
    }
}
