package com.odontorisas.subscription;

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
 * Garantías de la suscripción que viven en la base (add-subscriptions D1, D6; V37), con SQL crudo: lo que un error de la
 * aplicación tampoco puede romper. Los cinco contextos posibles: clínica A, clínica B, plataforma, ninguno y plataforma
 * con una organización en el contexto.
 */
@SpringBootTest
class SubscriptionDatabaseIT extends AbstractTenantAwareIntegrationTest {

    private static final String CHECK = "23514";
    private static final String UNIQUE = "23505";
    private static final String FOREIGN_KEY = "23503";
    private static final String NO_PERMISSION = "42501";
    private static final String APPEND_ONLY = "55000";

    private long orgA;
    private long orgB;
    private long clinicUser;
    private long platformUser;

    private record Context(Long user, Long org) {}

    @BeforeEach
    void seed() throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            String suffix = UUID.randomUUID().toString();
            orgA = id(s, "INSERT INTO organizations (name, slug) VALUES ('A', 'sub-a-" + suffix + "') RETURNING id");
            orgB = id(s, "INSERT INTO organizations (name, slug) VALUES ('B', 'sub-b-" + suffix + "') RETURNING id");
            clinicUser = id(s, "INSERT INTO users (email, password_hash) VALUES ('sub-" + suffix + "@test.local', 'x') RETURNING id");
            platformUser = id(s, "INSERT INTO users (email, password_hash) VALUES ('plat-" + suffix + "@test.local', 'x') RETURNING id");
            s.execute("INSERT INTO platform_admins (user_id) VALUES (" + platformUser + ")");
        }
    }

    private static long id(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private Map<String, String> payment(long org) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("organization_id", String.valueOf(org));
        row.put("kind", "'PAYMENT'");
        row.put("plan_code", "'BASIC'");
        row.put("covers_from", "DATE '2027-04-01'");
        row.put("covers_until", "DATE '2027-04-30'");
        row.put("amount", "120.00");
        row.put("months", "1");
        row.put("transferred_on", "DATE '2027-03-30'");
        row.put("operation_number", "'00451287'");
        row.put("reason", "NULL");
        row.put("request_id", "'" + UUID.randomUUID() + "'");
        row.put("registered_at", "now()");
        row.put("registered_by_user_id", String.valueOf(platformUser));
        return row;
    }

    private Map<String, String> courtesy(long org) {
        Map<String, String> row = payment(org);
        row.put("kind", "'COURTESY'");
        row.put("reason", "'Extensión de la prueba'");
        for (String column : new String[] {"plan_code", "amount", "months", "transferred_on", "operation_number"}) {
            row.put(column, "NULL");
        }
        return row;
    }

    private Map<String, String> annulment(long org, long periodId) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("organization_id", String.valueOf(org));
        row.put("period_id", String.valueOf(periodId));
        row.put("reason", "'clínica equivocada'");
        row.put("annulled_at", "now()");
        row.put("annulled_by_user_id", String.valueOf(platformUser));
        return row;
    }

    private static Map<String, String> with(Map<String, String> row, String column, String value) {
        row.put(column, value);
        return row;
    }

    private static String insert(String table, Map<String, String> row) {
        return "INSERT INTO " + table + " (" + String.join(", ", row.keySet()) + ") VALUES ("
            + String.join(", ", row.values()) + ")";
    }

    private long stored(String table, Map<String, String> row) throws SQLException {
        try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
            return id(s, insert(table, row) + " RETURNING id");
        }
    }

    @FunctionalInterface
    private interface SqlWork {
        long run(Statement s) throws SQLException;
    }

    /** Como rol de aplicación en ese contexto, en una transacción que se revierte. */
    private long as(Context context, SqlWork work) throws SQLException {
        try (Connection app = appConnection(); Statement s = app.createStatement()) {
            app.setAutoCommit(false);
            try {
                bind(s, context);
                return work.run(s);
            } finally {
                app.rollback();
            }
        }
    }

    private static void bind(Statement s, Context context) throws SQLException {
        if (context.user() != null) {
            s.execute("SET LOCAL app.user_id = '" + context.user() + "'");
        }
        if (context.org() != null) {
            s.execute("SET LOCAL app.organization_id = '" + context.org() + "'");
        }
    }

    private Context clinicA() {
        return new Context(clinicUser, orgA);
    }

    private Context platform() {
        return new Context(platformUser, null);
    }

    private void assertRejects(Context context, String sql, String sqlState) {
        assertThatThrownBy(() -> as(context, s -> s.executeUpdate(sql))).as(sql)
            .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(sqlState));
    }

    private void assertOwnerRejects(String sql, String sqlState) {
        assertThatThrownBy(() -> {
            try (Connection owner = ownerConnection(); Statement s = owner.createStatement()) {
                s.execute(sql);
            }
        }).as(sql).isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(sqlState));
    }

    /** Cuántas filas de las dos clínicas de esta prueba ve, sin que la consulta filtre por la del contexto. */
    private long visible(Context context, String table) throws SQLException {
        return as(context, s -> id(s, "SELECT count(*) FROM " + table + " WHERE organization_id IN (" + orgA + ", " + orgB + ")"));
    }

    // ---- quién lee ----

    @Test
    void a_clinic_sees_only_its_periods_the_platform_all_and_nobody_else_any() throws SQLException {
        long periodA = stored("subscription_period", payment(orgA));
        stored("subscription_period_annulment", annulment(orgA, periodA));
        stored("subscription_period", payment(orgB));
        stored("subscription_period", with(payment(orgB), "covers_until", "DATE '2027-05-30'"));

        assertThat(visible(clinicA(), "subscription_period")).isEqualTo(1);
        assertThat(visible(new Context(clinicUser, orgB), "subscription_period")).isEqualTo(2);
        assertThat(visible(platform(), "subscription_period")).isEqualTo(3);
        assertThat(visible(new Context(null, null), "subscription_period")).isZero();
        assertThat(visible(new Context(clinicUser, null), "subscription_period")).isZero();
        assertThat(visible(new Context(platformUser, orgA), "subscription_period"))
            .as("con una organización en el contexto, la identidad de plataforma no amplía nada").isEqualTo(1);

        assertThat(visible(clinicA(), "subscription_period_annulment")).isEqualTo(1);
        assertThat(visible(new Context(clinicUser, orgB), "subscription_period_annulment")).isZero();
        assertThat(visible(platform(), "subscription_period_annulment")).isEqualTo(1);
    }

    /** Al volver al pool, la variable local de la transacción anterior queda en '' y no ausente. */
    @Test
    void a_reused_connection_with_empty_variables_does_not_fail_nor_leak() throws SQLException {
        stored("subscription_period", payment(orgA));
        try (Connection app = appConnection(); Statement s = app.createStatement()) {
            app.setAutoCommit(false);
            bind(s, clinicA());
            app.commit();

            assertThat(id(s, "SELECT count(*) FROM subscription_period")).isZero();
            s.execute("SET LOCAL app.user_id = '" + platformUser + "'");
            assertThat(id(s, "SELECT count(*) FROM subscription_period WHERE organization_id = " + orgA)).isEqualTo(1);
            app.rollback();
        }
    }

    // ---- quién inserta ----

    @Test
    void only_the_platform_inserts_periods_and_annulments() throws SQLException {
        long periodA = stored("subscription_period", payment(orgA));

        for (Context context : new Context[] {clinicA(), new Context(clinicUser, null), new Context(null, null),
            new Context(platformUser, orgA)}) {
            assertRejects(context, insert("subscription_period", payment(orgA)), NO_PERMISSION);
            assertRejects(context, insert("subscription_period", payment(orgB)), NO_PERMISSION);
            assertRejects(context, insert("subscription_period_annulment", annulment(orgA, periodA)), NO_PERMISSION);
        }

        assertThat(as(platform(), s -> s.executeUpdate(insert("subscription_period", payment(orgA))))).isEqualTo(1);
        assertThat(as(platform(), s -> s.executeUpdate(insert("subscription_period_annulment", annulment(orgA, periodA)))))
            .isEqualTo(1);
    }

    // ---- forma de cada tipo ----

    @Test
    void a_payment_needs_all_its_data_and_no_reason() throws SQLException {
        for (String column : new String[] {"plan_code", "amount", "months", "transferred_on", "operation_number"}) {
            assertOwnerRejects(insert("subscription_period", with(payment(orgA), column, "NULL")), CHECK);
        }
        for (String[] invalid : new String[][] {{"amount", "0"}, {"amount", "-1"}, {"months", "0"}, {"months", "25"},
            {"operation_number", "'  '"}, {"reason", "'x'"}, {"kind", "'GIFT'"}, {"covers_until", "DATE '2027-03-31'"}}) {
            assertOwnerRejects(insert("subscription_period", with(payment(orgA), invalid[0], invalid[1])), CHECK);
        }
        assertOwnerRejects(insert("subscription_period", with(payment(orgA), "plan_code", "'NADA'")), FOREIGN_KEY);
    }

    @Test
    void a_courtesy_needs_a_reason_and_no_payment_data() throws SQLException {
        stored("subscription_period", courtesy(orgA));
        stored("subscription_period", with(courtesy(orgA), "plan_code", "'BASIC'"));

        for (String reason : new String[] {"NULL", "'  '"}) {
            assertOwnerRejects(insert("subscription_period", with(courtesy(orgA), "reason", reason)), CHECK);
        }
        for (String[] extra : new String[][] {{"amount", "1"}, {"months", "1"}, {"transferred_on", "DATE '2027-01-01'"},
            {"operation_number", "'1'"}}) {
            assertOwnerRejects(insert("subscription_period", with(courtesy(orgA), extra[0], extra[1])), CHECK);
        }
    }

    @Test
    void a_request_id_is_unique_across_clinics_and_a_period_is_annulled_once() throws SQLException {
        Map<String, String> first = payment(orgA);
        long period = stored("subscription_period", first);
        stored("subscription_period_annulment", annulment(orgA, period));

        assertOwnerRejects(insert("subscription_period", with(payment(orgB), "request_id", first.get("request_id"))), UNIQUE);
        assertOwnerRejects(insert("subscription_period_annulment", annulment(orgA, period)), UNIQUE);
        long other = stored("subscription_period", payment(orgA));
        assertOwnerRejects(insert("subscription_period_annulment", annulment(orgB, other)), FOREIGN_KEY);
        assertOwnerRejects(insert("subscription_period_annulment", with(annulment(orgA, other), "reason", "' '")), CHECK);
    }

    // ---- lo que nadie puede cambiar ----

    @Test
    void periods_and_annulments_are_append_only_even_for_the_owner() throws SQLException {
        long period = stored("subscription_period", payment(orgA));
        long annulment = stored("subscription_period_annulment", annulment(orgA, period));

        for (String sql : new String[] {
            "UPDATE subscription_period SET covers_until = DATE '2030-01-01' WHERE id = " + period,
            "DELETE FROM subscription_period WHERE id = " + period,
            "UPDATE subscription_period_annulment SET reason = 'otro' WHERE id = " + annulment,
            "DELETE FROM subscription_period_annulment WHERE id = " + annulment,
            "TRUNCATE subscription_period_annulment",
            "TRUNCATE subscription_period CASCADE"}) {
            assertRejects(clinicA(), sql, NO_PERMISSION);
            assertRejects(platform(), sql, NO_PERMISSION);
            assertOwnerRejects(sql, APPEND_ONLY);
        }
    }

    /** {@code organizations} no tiene RLS: lo impide el permiso por columnas, también para la plataforma. */
    @Test
    void nobody_can_move_the_end_of_a_trial_but_the_rest_of_the_clinic_still_updates() throws SQLException {
        for (Context context : new Context[] {clinicA(), platform()}) {
            assertRejects(context, "UPDATE organizations SET trial_ends_on = DATE '2099-01-01' WHERE id = " + orgA, NO_PERMISSION);
        }
        assertThat(as(platform(), s -> s.executeUpdate(
            "UPDATE organizations SET name = 'Otra', status = 'SUSPENDED', updated_at = now() WHERE id = " + orgA))).isEqualTo(1);
        assertThat(as(platform(), s -> id(s, "SELECT id FROM organizations WHERE id = " + orgA + " FOR UPDATE"))).isEqualTo(orgA);
    }

    @Test
    void only_the_platform_changes_a_price_and_nobody_the_rest_of_the_catalog() throws SQLException {
        String price = "UPDATE subscription_plan SET list_price = 150 WHERE code = 'BASIC'";
        for (Context context : new Context[] {clinicA(), new Context(clinicUser, null), new Context(null, null),
            new Context(platformUser, orgA)}) {
            assertThat(as(context, s -> s.executeUpdate(price))).as("la política no le deja ninguna fila").isZero();
        }
        assertThat(as(platform(), s -> s.executeUpdate(price))).isEqualTo(1);
        assertRejects(platform(), "UPDATE subscription_plan SET list_price = 0 WHERE code = 'BASIC'", CHECK);

        for (Context context : new Context[] {clinicA(), platform()}) {
            for (String sql : new String[] {
                "UPDATE subscription_plan SET active = FALSE",
                "INSERT INTO subscription_plan (code, name) VALUES ('PRO', 'Pro')",
                "DELETE FROM subscription_plan",
                "INSERT INTO subscription_plan_module (plan_code, module) VALUES ('BASIC', 'CLINICAL_IMAGES')",
                "UPDATE subscription_plan_module SET module = 'CLINICAL_IMAGES'",
                "DELETE FROM subscription_plan_module"}) {
                assertRejects(context, sql, NO_PERMISSION);
            }
        }
    }
}
