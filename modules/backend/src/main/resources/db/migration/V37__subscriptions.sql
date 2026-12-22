-- Capacidad: add-subscriptions — lo que la clínica paga por usar Dentdesk (design.md D1, D6; ADR-0024).
--
--   organizations.trial_ends_on       último día de la prueba gratis, inclusive
--   subscription_plan                 catálogo de planes; solo cambia su precio de lista
--   subscription_plan_module          módulos adicionales que habilita cada plan
--   subscription_period               periodo cubierto por un pago o una cortesía: solo inserción
--   subscription_period_annulment     anulación de un periodo como asiento propio: solo inserción
--
-- El estado (prueba, al día, gracia, solo lectura) NO se guarda: sale de estas fechas y del día de hoy en Perú (D2).

-- ADD COLUMN con DEFAULT rellena a las clínicas existentes: su prueba empieza el día de esta migración. 30 días
-- contando el primero, por eso + 29. Las nuevas reciben lo mismo el día del alta, sin que la aplicación la escriba.
ALTER TABLE organizations
    ADD COLUMN trial_ends_on DATE NOT NULL DEFAULT ((now() AT TIME ZONE 'America/Lima')::date + 29);

CREATE TABLE subscription_plan (
    code        VARCHAR(30) PRIMARY KEY,
    name        VARCHAR(60) NOT NULL CHECK (btrim(name) <> ''),
    -- NULL = todavía sin precio: se muestra "consultar", nunca gratis.
    list_price  NUMERIC(10, 2) CHECK (list_price > 0),
    active      BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE subscription_plan_module (
    plan_code  VARCHAR(30) NOT NULL REFERENCES subscription_plan (code),
    module     VARCHAR(40) NOT NULL CHECK (module IN ('CLINICAL_IMAGES', 'ELECTRONIC_RECEIPTS')),
    PRIMARY KEY (plan_code, module)
);

INSERT INTO subscription_plan (code, name) VALUES ('BASIC', 'Básico');

CREATE TABLE subscription_period (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    kind                   VARCHAR(20) NOT NULL CHECK (kind IN ('PAYMENT', 'COURTESY')),
    -- NULL solo en una cortesía que prolonga la prueba: conserva todos los módulos (D8).
    plan_code              VARCHAR(30) REFERENCES subscription_plan (code),
    covers_from            DATE NOT NULL,
    covers_until           DATE NOT NULL,

    amount                 NUMERIC(10, 2),
    months                 INTEGER,
    transferred_on         DATE,
    operation_number       VARCHAR(60),
    reason                 VARCHAR(500),

    -- Identificador de la solicitud, único entre todas las clínicas: un reintento no duplica el periodo (D3).
    request_id             UUID NOT NULL,
    registered_at          TIMESTAMPTZ NOT NULL,
    registered_by_user_id  BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ck_subscription_period_range CHECK (covers_until >= covers_from),
    -- IS TRUE: una condición con NULL no se da por cumplida.
    CONSTRAINT ck_subscription_period_kind CHECK ((
        (kind = 'PAYMENT' AND plan_code IS NOT NULL AND amount > 0 AND months BETWEEN 1 AND 24
            AND transferred_on IS NOT NULL AND btrim(operation_number) <> '' AND reason IS NULL)
        OR
        (kind = 'COURTESY' AND btrim(reason) <> '' AND amount IS NULL AND months IS NULL
            AND transferred_on IS NULL AND operation_number IS NULL)
    ) IS TRUE),
    CONSTRAINT ux_subscription_period_request UNIQUE (request_id),
    CONSTRAINT ux_subscription_period_org_id UNIQUE (organization_id, id)
);

CREATE INDEX idx_subscription_period_org_until ON subscription_period (organization_id, covers_until);

CREATE TABLE subscription_period_annulment (
    id                   BIGSERIAL PRIMARY KEY,
    organization_id      BIGINT NOT NULL REFERENCES organizations (id),
    period_id            BIGINT NOT NULL,
    reason               VARCHAR(500) NOT NULL CHECK (btrim(reason) <> ''),
    annulled_at          TIMESTAMPTZ NOT NULL,
    annulled_by_user_id  BIGINT NOT NULL REFERENCES users (id),

    -- A lo sumo una anulación por periodo (D4).
    CONSTRAINT ux_subscription_period_annulment_period UNIQUE (period_id),
    CONSTRAINT fk_subscription_period_annulment_period FOREIGN KEY (organization_id, period_id)
        REFERENCES subscription_period (organization_id, id)
);

-- RLS de los periodos (D6): la clínica del contexto lee lo suyo; un administrador de plataforma SIN organización en el
-- contexto lee todo y es el único que inserta. Con missing_ok, al revés que las demás tablas: para la plataforma, no
-- tener organización es lo normal. NULLIF: al terminar una transacción la variable local queda en '' (como V28).
ALTER TABLE subscription_period ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_period FORCE ROW LEVEL SECURITY;
CREATE POLICY subscription_read ON subscription_period FOR SELECT
    USING (
        organization_id = NULLIF(current_setting('app.organization_id', true), '')::BIGINT
        OR (
            NULLIF(current_setting('app.organization_id', true), '') IS NULL
            AND EXISTS (SELECT 1 FROM platform_admins pa
                        WHERE pa.user_id = NULLIF(current_setting('app.user_id', true), '')::BIGINT)
        )
    );
CREATE POLICY subscription_platform_insert ON subscription_period FOR INSERT
    WITH CHECK (
        NULLIF(current_setting('app.organization_id', true), '') IS NULL
        AND EXISTS (SELECT 1 FROM platform_admins pa
                    WHERE pa.user_id = NULLIF(current_setting('app.user_id', true), '')::BIGINT)
    );

ALTER TABLE subscription_period_annulment ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_period_annulment FORCE ROW LEVEL SECURITY;
CREATE POLICY subscription_read ON subscription_period_annulment FOR SELECT
    USING (
        organization_id = NULLIF(current_setting('app.organization_id', true), '')::BIGINT
        OR (
            NULLIF(current_setting('app.organization_id', true), '') IS NULL
            AND EXISTS (SELECT 1 FROM platform_admins pa
                        WHERE pa.user_id = NULLIF(current_setting('app.user_id', true), '')::BIGINT)
        )
    );
CREATE POLICY subscription_platform_insert ON subscription_period_annulment FOR INSERT
    WITH CHECK (
        NULLIF(current_setting('app.organization_id', true), '') IS NULL
        AND EXISTS (SELECT 1 FROM platform_admins pa
                    WHERE pa.user_id = NULLIF(current_setting('app.user_id', true), '')::BIGINT)
    );

-- El catálogo lo lee cualquiera y su precio solo lo cambia la plataforma. SIN forzar: el dueño debe poder cambiarlo en
-- migraciones futuras también en Neon, donde no es superusuario.
ALTER TABLE subscription_plan ENABLE ROW LEVEL SECURITY;
CREATE POLICY plan_read ON subscription_plan FOR SELECT USING (TRUE);
CREATE POLICY plan_platform_update ON subscription_plan FOR UPDATE
    USING (
        NULLIF(current_setting('app.organization_id', true), '') IS NULL
        AND EXISTS (SELECT 1 FROM platform_admins pa
                    WHERE pa.user_id = NULLIF(current_setting('app.user_id', true), '')::BIGINT)
    );

CREATE FUNCTION subscription_append_only_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% es de solo inserción: no se modifica ni se borra (add-subscriptions D1)', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

-- Por SENTENCIA y no por fila: sin política de UPDATE ni DELETE, un dueño no superusuario (Neon) no alcanzaría ninguna
-- fila y el intento pasaría en silencio con "0 filas". TRUNCATE también: no pasa por la RLS ni por los triggers de fila,
-- y el dueño de las tablas lo tiene sin que nadie se lo conceda.
CREATE TRIGGER trg_subscription_period_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON subscription_period
    FOR EACH STATEMENT EXECUTE FUNCTION subscription_append_only_guard();
CREATE TRIGGER trg_subscription_period_annulment_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON subscription_period_annulment
    FOR EACH STATEMENT EXECUTE FUNCTION subscription_append_only_guard();

-- Los permisos por defecto de V6 dan SELECT, INSERT, UPDATE, DELETE: se recortan después del grant. En organizations,
-- UPDATE por columnas: la tabla no tiene RLS y el rol de la aplicación no debe poder mover trial_ends_on.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'odontorisas_app') THEN
        EXECUTE 'GRANT SELECT, INSERT ON subscription_period, subscription_period_annulment TO odontorisas_app';
        EXECUTE 'REVOKE UPDATE, DELETE ON subscription_period, subscription_period_annulment FROM odontorisas_app';
        EXECUTE 'GRANT USAGE, SELECT ON SEQUENCE subscription_period_id_seq, subscription_period_annulment_id_seq '
            || 'TO odontorisas_app';
        EXECUTE 'GRANT SELECT ON subscription_plan, subscription_plan_module TO odontorisas_app';
        EXECUTE 'REVOKE INSERT, UPDATE, DELETE ON subscription_plan, subscription_plan_module FROM odontorisas_app';
        EXECUTE 'GRANT UPDATE (list_price) ON subscription_plan TO odontorisas_app';
        EXECUTE 'REVOKE UPDATE ON organizations FROM odontorisas_app';
        EXECUTE 'GRANT UPDATE (name, type, status, updated_at) ON organizations TO odontorisas_app';
    END IF;
END $$;
