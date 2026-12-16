package com.odontorisas.billing;

import com.odontorisas.AbstractTenantAwareIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Garantías de {@code patient_payment} y {@code patient_payment_annulment} que viven en la base (add-patient-billing
 * design.md D1; V36), con SQL crudo: lo que una escritura por fuera del servicio tampoco puede romper. Las
 * restricciones y el trigger, por el dueño; la RLS y los permisos, por el rol de la aplicación.
 */
@SpringBootTest
class PatientPaymentDatabaseIT extends AbstractTenantAwareIntegrationTest {

    private static final String CHECK = "23514";
    private static final String NOT_NULL = "23502";
    private static final String UNIQUE = "23505";
    private static final String FOREIGN_KEY = "23503";
    private static final String NO_PERMISSION = "42501";
    private static final String APPEND_ONLY = "55000";

    private long orgA;
    private long orgB;
    private long user;
    private long patientA;
    private long patientB;

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            String suffix = UUID.randomUUID().toString();
            orgA = id(s, "INSERT INTO organizations (name, slug) VALUES ('A', 'pay-a-" + suffix + "') RETURNING id");
            orgB = id(s, "INSERT INTO organizations (name, slug) VALUES ('B', 'pay-b-" + suffix + "') RETURNING id");
            user = id(s, "INSERT INTO users (email, password_hash) VALUES ('pay-" + suffix + "@test.local', 'x') RETURNING id");
            patientA = id(s, patient(orgA));
            patientB = id(s, patient(orgB));
        }
    }

    private String patient(long org) {
        return "INSERT INTO patients (organization_id, full_name, birth_date, status, created_by, updated_by) VALUES ("
            + org + ", 'Paciente', '1990-01-01', 'ACTIVE', " + user + ", " + user + ") RETURNING id";
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** Columnas de un pago válido; cada test cambia la que prueba. */
    private Map<String, String> payment(long org, long patient) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("organization_id", String.valueOf(org));
        row.put("patient_id", String.valueOf(patient));
        row.put("amount", "50.00");
        row.put("method", "'CASH'");
        row.put("reference", "NULL");
        row.put("paid_on", "current_date");
        row.put("registered_at", "now()");
        row.put("registered_by_user_id", String.valueOf(user));
        row.put("registered_by_name", "'Recepción'");
        row.put("balance_after", "-50.00");
        row.put("request_id", "'" + UUID.randomUUID() + "'");
        row.put("created_by", String.valueOf(user));
        row.put("updated_by", String.valueOf(user));
        return row;
    }

    private Map<String, String> annulment(long org, long paymentId) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("organization_id", String.valueOf(org));
        row.put("payment_id", String.valueOf(paymentId));
        row.put("reason", "'monto equivocado'");
        row.put("annulled_on", "current_date");
        row.put("annulled_at", "now()");
        row.put("annulled_by_user_id", String.valueOf(user));
        row.put("annulled_by_name", "'Recepción'");
        row.put("created_by", String.valueOf(user));
        row.put("updated_by", String.valueOf(user));
        return row;
    }

    private static String insert(String table, Map<String, String> row) {
        return "INSERT INTO " + table + " (" + String.join(", ", row.keySet()) + ") VALUES ("
            + String.join(", ", row.values()) + ")";
    }

    private static Map<String, String> with(Map<String, String> row, String column, String value) {
        row.put(column, value);
        return row;
    }

    private long stored(String table, Map<String, String> row) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, insert(table, row) + " RETURNING id");
        }
    }

    private void assertOwnerRejects(String sql, String sqlState) {
        assertThatThrownBy(() -> {
            try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
                s.execute(sql);
            }
        }).as(sql).isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(sqlState));
    }

    /** Como rol de aplicación en la clínica {@code org}, en una transacción que se revierte. */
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

    private void assertAppRejects(long org, String sql, String sqlState) {
        assertThatThrownBy(() -> asApp(org, s -> s.execute(sql))).as(sql)
            .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(sqlState));
    }

    @FunctionalInterface
    private interface SqlWork {
        void run(Statement s) throws SQLException;
    }

    private long countAs(long org, String table) throws SQLException {
        long[] count = new long[1];
        asApp(org, s -> count[0] = id(s, "SELECT count(*) FROM " + table));
        return count[0];
    }

    // ---- aislamiento ----

    @Test
    void each_clinic_only_sees_its_own_payments_and_annulments() throws SQLException {
        long paymentA = stored("patient_payment", payment(orgA, patientA));
        stored("patient_payment_annulment", annulment(orgA, paymentA));

        assertThat(countAs(orgA, "patient_payment")).isEqualTo(1);
        assertThat(countAs(orgA, "patient_payment_annulment")).isEqualTo(1);
        assertThat(countAs(orgB, "patient_payment")).isZero();
        assertThat(countAs(orgB, "patient_payment_annulment")).isZero();
    }

    @Test
    void the_app_role_cannot_insert_rows_of_another_clinic() throws SQLException {
        long paymentB = stored("patient_payment", payment(orgB, patientB));

        assertAppRejects(orgA, insert("patient_payment", payment(orgB, patientB)), NO_PERMISSION);
        assertAppRejects(orgA, insert("patient_payment_annulment", annulment(orgB, paymentB)), NO_PERMISSION);
    }

    @Test
    void composite_keys_reject_a_patient_or_payment_of_another_clinic() throws SQLException {
        long paymentA = stored("patient_payment", payment(orgA, patientA));

        assertOwnerRejects(insert("patient_payment", payment(orgA, patientB)), FOREIGN_KEY);
        assertOwnerRejects(insert("patient_payment_annulment", annulment(orgB, paymentA)), FOREIGN_KEY);
    }

    // ---- restricciones ----

    @Test
    void invalid_payments_are_rejected() {
        for (String amount : new String[] {"0", "-1.00"}) {
            assertOwnerRejects(insert("patient_payment", with(payment(orgA, patientA), "amount", amount)), CHECK);
        }
        assertOwnerRejects(insert("patient_payment", with(payment(orgA, patientA), "method", "'CHEQUE'")), CHECK);
        for (String blank : new String[] {"''", "'   '"}) {
            assertOwnerRejects(insert("patient_payment", with(payment(orgA, patientA), "reference", blank)), CHECK);
            assertOwnerRejects(insert("patient_payment", with(payment(orgA, patientA), "registered_by_name", blank)), CHECK);
        }
    }

    @Test
    void a_blank_reason_or_annuller_is_rejected() throws SQLException {
        long payment = stored("patient_payment", payment(orgA, patientA));

        assertOwnerRejects(insert("patient_payment_annulment", with(annulment(orgA, payment), "reason", "'  '")), CHECK);
        assertOwnerRejects(insert("patient_payment_annulment", with(annulment(orgA, payment), "annulled_by_name", "''")),
            CHECK);
    }

    @Test
    void every_column_is_mandatory_except_the_reference() throws SQLException {
        for (String column : payment(orgA, patientA).keySet()) {
            if (!column.equals("reference")) {
                assertOwnerRejects(insert("patient_payment", with(payment(orgA, patientA), column, "NULL")), NOT_NULL);
            }
        }
        long payment = stored("patient_payment", payment(orgA, patientA));
        for (String column : annulment(orgA, payment).keySet()) {
            assertOwnerRejects(insert("patient_payment_annulment", with(annulment(orgA, payment), column, "NULL")), NOT_NULL);
        }
    }

    @Test
    void a_request_id_is_used_once_per_clinic() throws SQLException {
        Map<String, String> first = payment(orgA, patientA);
        stored("patient_payment", first);

        assertOwnerRejects(insert("patient_payment", first), UNIQUE);
        // Otra clínica puede tener el mismo identificador: no se enteran una de la otra.
        stored("patient_payment", with(payment(orgB, patientB), "request_id", first.get("request_id")));
    }

    @Test
    void a_payment_is_annulled_at_most_once() throws SQLException {
        long payment = stored("patient_payment", payment(orgA, patientA));
        stored("patient_payment_annulment", annulment(orgA, payment));

        assertOwnerRejects(insert("patient_payment_annulment", annulment(orgA, payment)), UNIQUE);
    }

    // ---- inmutabilidad ----

    @Test
    void neither_the_app_role_nor_the_owner_can_change_or_delete_a_payment_or_an_annulment() throws SQLException {
        long payment = stored("patient_payment", payment(orgA, patientA));
        long annulment = stored("patient_payment_annulment", annulment(orgA, payment));

        for (String sql : new String[] {
            "UPDATE patient_payment SET amount = 1 WHERE id = " + payment,
            "DELETE FROM patient_payment WHERE id = " + payment,
            "UPDATE patient_payment_annulment SET reason = 'otro' WHERE id = " + annulment,
            "DELETE FROM patient_payment_annulment WHERE id = " + annulment}) {
            assertAppRejects(orgA, sql, NO_PERMISSION);
            assertOwnerRejects(sql, APPEND_ONLY);
        }

        assertThat(countAs(orgA, "patient_payment WHERE amount = 50.00")).isEqualTo(1);
        assertThat(countAs(orgA, "patient_payment_annulment WHERE reason = 'monto equivocado'")).isEqualTo(1);
    }
}
