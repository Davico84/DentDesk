package com.odontorisas.subscription;

import com.odontorisas.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static com.odontorisas.ClinicalSignerFixtures.TODAY_IN_PERU_SQL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V37 sobre una base que ya tenía clínicas, migrada como en Neon: dueño de las tablas pero no superusuario
 * (add-subscriptions D1). Las fechas se comparan en Perú, nunca con {@code current_date}.
 */
class SubscriptionMigrationIT extends AbstractIntegrationTest {

    @Test
    void existing_and_new_clinics_get_a_thirty_day_trial_and_the_owner_cannot_rewrite_periods() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String role = "sub_owner_" + suffix;
        String database = "subs_" + suffix;
        try (Connection su = ownerConnection(); Statement st = su.createStatement()) {
            st.execute("CREATE ROLE " + role + " LOGIN PASSWORD 'x' NOSUPERUSER NOBYPASSRLS NOCREATEROLE NOCREATEDB");
            st.execute("CREATE DATABASE " + database + " OWNER " + role);
        }
        String url = ownerJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + database + "$1");

        flyway(url, role, "36").migrate();
        try (Connection owner = DriverManager.getConnection(url, role, "x"); Statement s = owner.createStatement()) {
            s.execute("INSERT INTO organizations (id, name, slug, created_at) "
                + "VALUES (1, 'Antigua', 'antigua', now() - interval '3 months')");

            flyway(url, role, "37").migrate();
            s.execute("INSERT INTO organizations (id, name, slug) VALUES (2, 'Nueva', 'nueva')");

            assertThat(count(s, "SELECT count(*) FROM organizations WHERE trial_ends_on = " + TODAY_IN_PERU_SQL + " + 29"))
                .as("30 días contando hoy, para la que ya existía y para la nueva").isEqualTo(2);

            // El dueño no superusuario no alcanza filas por la RLS: sin el trigger por sentencia, "0 filas" y sin error. Y
            // TRUNCATE, que no pasa por la RLS, vaciaría la tabla.
            for (String table : new String[] {"subscription_period", "subscription_period_annulment"}) {
                for (String sql : new String[] {"UPDATE " + table + " SET reason = 'otro'", "DELETE FROM " + table,
                    "TRUNCATE " + table + " CASCADE"}) {
                    assertThatThrownBy(() -> s.execute(sql)).as(sql).isInstanceOfSatisfying(SQLException.class,
                        e -> assertThat(e.getSQLState()).isEqualTo("55000"));
                }
            }
            // Una migración futura podrá cambiar el catálogo: la RLS de los planes no está forzada.
            assertThat(s.executeUpdate("UPDATE subscription_plan SET name = 'Básico' WHERE code = 'BASIC'")).isEqualTo(1);
        }
    }

    private static long count(Statement s, String sql) throws SQLException {
        try (ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static Flyway flyway(String url, String user, String target) {
        return Flyway.configure().dataSource(url, user, "x").locations("classpath:db/migration").target(target).load();
    }
}
