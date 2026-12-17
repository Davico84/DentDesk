-- Capacidad: add-patient-billing — los pagos a cuenta del paciente y su anulación (design.md D1).
--
--   patient_payment            pago a cuenta: solo inserción
--   patient_payment_annulment  anulación de un pago como asiento propio: solo inserción
--
-- Los cargos NO se guardan: salen de treatment (ADR-0023), así el saldo no puede contradecirlos.
--
-- Aislamiento como V34: organization_id propio, FK COMPUESTAS por clínica (sin ON DELETE CASCADE, ADR-0014 D4) y FORCE
-- ROW LEVEL SECURITY con organization_isolation (USING rige también el INSERT). De solo inserción también en la base:
-- sin UPDATE ni DELETE para el rol de la aplicación y con un trigger (55000) que cubre al dueño. Solo crea objetos, no
-- toca filas: la aplica igual un dueño no superusuario (Neon).

CREATE TABLE patient_payment (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    patient_id             BIGINT NOT NULL,

    amount                 NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    method                 VARCHAR(20) NOT NULL CHECK (method IN ('CASH', 'YAPE', 'PLIN', 'TRANSFER', 'CARD')),
    -- Sin referencia = NULL; el servicio normaliza vacía o en blanco a NULL y la base no admite ''.
    reference              VARCHAR(60) CHECK (reference IS NULL OR btrim(reference) <> ''),

    -- Día de la clínica, fijado por el servidor: la regla del mismo día y la caja comparan fechas, sin zonas.
    paid_on                DATE NOT NULL,
    registered_at          TIMESTAMPTZ NOT NULL,
    registered_by_user_id  BIGINT NOT NULL REFERENCES users (id),
    registered_by_name     VARCHAR(120) NOT NULL CHECK (btrim(registered_by_name) <> ''),

    -- Saldo que quedó tras el pago, para el recibo (D3). Negativo = a favor del paciente.
    balance_after          NUMERIC(12, 2) NOT NULL,
    -- Identificador de la solicitud: un reintento no duplica el pago (D3).
    request_id             UUID NOT NULL,

    -- updated_* por la regla de autoría completa (docs/backend.md §8.6); la fila no se actualiza nunca.
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by             BIGINT NOT NULL REFERENCES users (id),
    updated_by             BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_patient_payment_org_id UNIQUE (organization_id, id),
    CONSTRAINT ux_patient_payment_request UNIQUE (organization_id, request_id),
    CONSTRAINT fk_patient_payment_patient FOREIGN KEY (organization_id, patient_id)
        REFERENCES patients (organization_id, id)
);

CREATE INDEX idx_patient_payment_patient ON patient_payment (patient_id, paid_on);
CREATE INDEX idx_patient_payment_org_paid_on ON patient_payment (organization_id, paid_on);

CREATE TABLE patient_payment_annulment (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    payment_id             BIGINT NOT NULL,

    reason                 VARCHAR(500) NOT NULL CHECK (btrim(reason) <> ''),
    annulled_on            DATE NOT NULL,
    annulled_at            TIMESTAMPTZ NOT NULL,
    annulled_by_user_id    BIGINT NOT NULL REFERENCES users (id),
    annulled_by_name       VARCHAR(120) NOT NULL CHECK (btrim(annulled_by_name) <> ''),

    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by             BIGINT NOT NULL REFERENCES users (id),
    updated_by             BIGINT NOT NULL REFERENCES users (id),

    -- A lo sumo una anulación por pago (D4).
    CONSTRAINT ux_patient_payment_annulment_payment UNIQUE (organization_id, payment_id),
    CONSTRAINT fk_patient_payment_annulment_payment FOREIGN KEY (organization_id, payment_id)
        REFERENCES patient_payment (organization_id, id)
);

CREATE INDEX idx_patient_payment_annulment_org_annulled_on ON patient_payment_annulment (organization_id, annulled_on);

ALTER TABLE patient_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE patient_payment FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON patient_payment
    USING (organization_id = current_setting('app.organization_id')::bigint);

ALTER TABLE patient_payment_annulment ENABLE ROW LEVEL SECURITY;
ALTER TABLE patient_payment_annulment FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON patient_payment_annulment
    USING (organization_id = current_setting('app.organization_id')::bigint);

CREATE FUNCTION patient_payment_append_only_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% es de solo inserción: no se modifica ni se borra (add-patient-billing D1)', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_patient_payment_append_only
    BEFORE UPDATE OR DELETE ON patient_payment
    FOR EACH ROW EXECUTE FUNCTION patient_payment_append_only_guard();

CREATE TRIGGER trg_patient_payment_annulment_append_only
    BEFORE UPDATE OR DELETE ON patient_payment_annulment
    FOR EACH ROW EXECUTE FUNCTION patient_payment_append_only_guard();

-- Los DEFAULT PRIVILEGES de V6 dan SELECT, INSERT, UPDATE, DELETE: se recortan después del grant.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'odontorisas_app') THEN
        EXECUTE 'GRANT SELECT, INSERT ON patient_payment, patient_payment_annulment TO odontorisas_app';
        EXECUTE 'REVOKE UPDATE, DELETE ON patient_payment, patient_payment_annulment FROM odontorisas_app';
        EXECUTE 'GRANT USAGE, SELECT ON SEQUENCE patient_payment_id_seq, patient_payment_annulment_id_seq '
            || 'TO odontorisas_app';
    END IF;
END $$;
