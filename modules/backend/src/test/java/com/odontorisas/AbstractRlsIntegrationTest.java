package com.odontorisas;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Base para tests de Row-Level Security. Reutiliza el PostgreSQL de {@link AbstractIntegrationTest}
 * (donde Flyway ya aplicó el esquema como superusuario/owner) y añade un rol de aplicación
 * <b>no-owner, no-superuser</b> (como en producción): es el único contexto en el que RLS aplica de
 * verdad (el superusuario y el owner la saltan). Las aserciones de aislamiento se hacen con una
 * conexión JDBC directa como ese rol.
 */
@org.testcontainers.junit.jupiter.Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractRlsIntegrationTest extends AbstractIntegrationTest {

    protected static final String APP_USER = "odontorisas_app";
    protected static final String APP_PWD = "app_pwd";

    private static volatile boolean prepared = false;

    /** Conexión como rol de aplicación (no-owner, no-superuser) — sujeto a RLS. */
    protected Connection appConnection() throws SQLException {
        ensureAppRole();
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), APP_USER, APP_PWD);
    }

    /** Crea el rol de app (idempotente) y le concede DML sobre el esquema ya migrado. */
    protected static synchronized void ensureAppRole() throws SQLException {
        if (prepared) {
            return;
        }
        try (Connection c = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement s = c.createStatement()) {
            s.execute("DO $$ BEGIN "
                + "IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '" + APP_USER + "') THEN "
                + "CREATE ROLE " + APP_USER + " LOGIN NOSUPERUSER NOBYPASSRLS PASSWORD '" + APP_PWD + "'; "
                + "END IF; END $$;");
            s.execute("GRANT USAGE ON SCHEMA public TO " + APP_USER);
        }
        prepared = true;
        grantDmlOnMigratedSchema();
    }

    /**
     * Concede DML sobre las tablas ya existentes. Es idempotente y se puede reinvocar: los
     * {@code GRANT ... ON ALL TABLES} solo alcanzan a las tablas que existen <b>en ese momento</b>,
     * así que si el rol se crea antes de que Flyway migre (lo que hace
     * {@code AbstractTenantAwareIntegrationTest}, porque el pool necesita el rol para conectar),
     * hay que volver a concederlos <b>después</b> de la migración.
     */
    protected static void grantDmlOnMigratedSchema() throws SQLException {
        try (Connection c = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement s = c.createStatement()) {
            s.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO " + APP_USER);
            s.execute("GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO " + APP_USER);
            // Funciones con EXECUTE revocado a PUBLIC (V32 clinic_capacity_facts): en producción el rol existe
            // al migrar y la migración se lo concede; acá el rol puede nacer antes o después.
            s.execute("GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO " + APP_USER);
            // Tablas de solo inserción (V34, add-treatments design.md D2): la migración le quita UPDATE/DELETE al
            // rol de app y el GRANT de arriba se los devolvería, con lo que el test dejaría de probar producción.
            s.execute("DO $$ BEGIN IF to_regclass('public.treatment') IS NOT NULL THEN "
                + "REVOKE UPDATE, DELETE ON treatment, treatment_annulment FROM " + APP_USER + "; "
                + "REVOKE DELETE ON treatment_procedure FROM " + APP_USER + "; END IF; END $$");
            // Plan y presupuesto (V35, add-treatment-plans design.md D2): se anulan, no se borran.
            s.execute("DO $$ BEGIN IF to_regclass('public.treatment_plan') IS NOT NULL THEN "
                + "REVOKE DELETE ON treatment_plan, treatment_plan_block FROM " + APP_USER + "; END IF; END $$");
            // Pagos y anulaciones (V36, add-patient-billing design.md D1): solo inserción.
            s.execute("DO $$ BEGIN IF to_regclass('public.patient_payment') IS NOT NULL THEN "
                + "REVOKE UPDATE, DELETE ON patient_payment, patient_payment_annulment FROM " + APP_USER
                + "; END IF; END $$");
            // Suscripciones (V37, add-subscriptions design.md D1): periodos de solo inserción, catálogo con solo el
            // precio actualizable y organizations por columnas, para que nadie mueva trial_ends_on.
            s.execute("DO $$ BEGIN IF to_regclass('public.subscription_period') IS NOT NULL THEN "
                + "REVOKE UPDATE, DELETE ON subscription_period, subscription_period_annulment FROM " + APP_USER + "; "
                + "REVOKE INSERT, UPDATE, DELETE ON subscription_plan, subscription_plan_module FROM " + APP_USER + "; "
                + "GRANT UPDATE (list_price) ON subscription_plan TO " + APP_USER + "; "
                + "REVOKE UPDATE ON organizations FROM " + APP_USER + "; "
                + "GRANT UPDATE (name, type, status, updated_at) ON organizations TO " + APP_USER
                + "; END IF; END $$");
        }
    }
}
