-- Capacidad: add-treatments — el tarifario de la clínica y los tratamientos realizados (design.md D1, D2).
--
--   treatment_procedure  tarifario de la clínica: editable por el ADMIN, se desactiva, nunca se borra
--   treatment            tratamiento REALIZADO, firmado: solo inserción
--   treatment_annulment  anulación de un tratamiento como asiento propio: solo inserción
--
-- Misma regla de aislamiento que V21/V32: organization_id propio, FK COMPUESTAS por tenant (sin ON DELETE
-- CASCADE, ADR-0014 D4), índice por organización y FORCE ROW LEVEL SECURITY con organization_isolation. La
-- política solo tiene USING, que PostgreSQL aplica también a las filas nuevas (INSERT) al no haber WITH CHECK.
--
-- Tratamiento y anulación son de solo inserción también en la base (D2): sin UPDATE ni DELETE para el rol de
-- la aplicación, y un trigger que rechaza igual (código 55000, como V20/V22) para cubrir a un grant futuro o al
-- dueño de la base, que salta los permisos pero no los triggers. El estado ANULADO se deriva de que exista la
-- anulación: no hay columna de estado que mantener sincronizada.

-- Sin elementos repetidos en un arreglo. Un CHECK no admite subconsultas; una función IMMUTABLE sí.
CREATE FUNCTION array_has_no_duplicates(anyarray) RETURNS boolean
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS $$
    SELECT count(*) = count(DISTINCT e) FROM unnest($1) AS e
$$;

CREATE TABLE treatment_procedure (
    id               BIGSERIAL PRIMARY KEY,
    organization_id  BIGINT NOT NULL REFERENCES organizations (id),

    name             VARCHAR(150) NOT NULL CHECK (btrim(name) <> ''),
    -- Sin código = NULL; el servicio normaliza vacío o en blanco a NULL y la base no admite ''.
    code             VARCHAR(30) CHECK (code IS NULL OR btrim(code) <> ''),
    price            NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    active           BOOLEAN NOT NULL DEFAULT TRUE,

    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by       BIGINT NOT NULL REFERENCES users (id),
    updated_by       BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_treatment_procedure_org_id UNIQUE (organization_id, id)
);

-- Únicos en la clínica sin distinguir mayúsculas; dos procedimientos sin código no chocan (NULL).
CREATE UNIQUE INDEX ux_treatment_procedure_org_name ON treatment_procedure (organization_id, lower(name));
CREATE UNIQUE INDEX ux_treatment_procedure_org_code ON treatment_procedure (organization_id, lower(code))
    WHERE code IS NOT NULL;
CREATE INDEX idx_treatment_procedure_organization ON treatment_procedure (organization_id);

CREATE TABLE treatment (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    patient_id             BIGINT NOT NULL,
    procedure_id           BIGINT NOT NULL,

    -- Copia del tarifario al registrar (D5): un cambio posterior del tarifario no los altera.
    procedure_name         VARCHAR(150) NOT NULL CHECK (btrim(procedure_name) <> ''),
    procedure_code         VARCHAR(30) CHECK (procedure_code IS NULL OR btrim(procedure_code) <> ''),
    price                  NUMERIC(10, 2) NOT NULL CHECK (price >= 0),

    -- Día clínico en la zona de la clínica (D3), no un instante.
    performed_on           DATE NOT NULL,

    location_kind          VARCHAR(20) NOT NULL CHECK (location_kind IN ('GENERAL', 'TOOTH', 'TOOTH_RANGE')),
    teeth                  SMALLINT[] NOT NULL DEFAULT '{}',
    surfaces               VARCHAR(1)[] NOT NULL DEFAULT '{}',

    observation            VARCHAR(1000),
    consultation_note_id   BIGINT,

    -- Firma fotografiada (ADR-0016 D1, ADR-0018 D6): un cambio posterior de la credencial no la altera.
    signed_by_user_id      BIGINT NOT NULL REFERENCES users (id),
    signer_full_name       VARCHAR(120) NOT NULL,
    signer_cop_number      VARCHAR(10) NOT NULL,
    signer_licensed_until  DATE NOT NULL,
    registered_at          TIMESTAMPTZ NOT NULL,

    -- updated_* por la regla de autoría completa (docs/backend.md §8.6); la fila no se actualiza nunca.
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by             BIGINT NOT NULL REFERENCES users (id),
    updated_by             BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_treatment_org_id UNIQUE (organization_id, id),

    CONSTRAINT fk_treatment_patient FOREIGN KEY (organization_id, patient_id)
        REFERENCES patients (organization_id, id),
    CONSTRAINT fk_treatment_procedure FOREIGN KEY (organization_id, procedure_id)
        REFERENCES treatment_procedure (organization_id, id),
    -- Sin ON DELETE: una nota con tratamientos enlazados no se puede descartar (el servicio la trata como no
    -- vacía; la FK es la red).
    CONSTRAINT fk_treatment_consultation_note FOREIGN KEY (organization_id, consultation_note_id)
        REFERENCES consultation_note (organization_id, id),

    -- Ubicación (D1). Sin NULL que esquive los CHECK: columnas NOT NULL y sin elementos NULL.
    CONSTRAINT treatment_teeth_no_nulls CHECK (array_position(teeth, NULL) IS NULL),
    CONSTRAINT treatment_surfaces_no_nulls CHECK (array_position(surfaces, NULL) IS NULL),
    CONSTRAINT treatment_teeth_valid_fdi CHECK (teeth <@ ARRAY[
        11, 12, 13, 14, 15, 16, 17, 18, 21, 22, 23, 24, 25, 26, 27, 28,
        31, 32, 33, 34, 35, 36, 37, 38, 41, 42, 43, 44, 45, 46, 47, 48,
        51, 52, 53, 54, 55, 61, 62, 63, 64, 65, 71, 72, 73, 74, 75, 81, 82, 83, 84, 85]::SMALLINT[]),
    CONSTRAINT treatment_surfaces_valid CHECK (surfaces <@ ARRAY['M', 'D', 'V', 'P', 'L', 'O', 'I']::VARCHAR(1)[]),
    CONSTRAINT treatment_teeth_distinct CHECK (array_has_no_duplicates(teeth)),
    CONSTRAINT treatment_surfaces_distinct CHECK (array_has_no_duplicates(surfaces)),
    CONSTRAINT treatment_location_coherent CHECK (
        (location_kind = 'GENERAL' AND cardinality(teeth) = 0 AND cardinality(surfaces) = 0)
        OR (location_kind = 'TOOTH' AND cardinality(teeth) = 1)
        OR (location_kind = 'TOOTH_RANGE' AND cardinality(teeth) >= 2 AND cardinality(surfaces) = 0)
    )
);

CREATE INDEX idx_treatment_organization ON treatment (organization_id);
CREATE INDEX idx_treatment_patient ON treatment (patient_id, performed_on);
CREATE INDEX idx_treatment_consultation_note ON treatment (consultation_note_id)
    WHERE consultation_note_id IS NOT NULL;
CREATE INDEX idx_treatment_procedure ON treatment (procedure_id);

CREATE TABLE treatment_annulment (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    treatment_id           BIGINT NOT NULL,

    reason                 VARCHAR(500) NOT NULL CHECK (btrim(reason) <> ''),

    signed_by_user_id      BIGINT NOT NULL REFERENCES users (id),
    signer_full_name       VARCHAR(120) NOT NULL,
    signer_cop_number      VARCHAR(10) NOT NULL,
    signer_licensed_until  DATE NOT NULL,
    annulled_at            TIMESTAMPTZ NOT NULL,

    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by             BIGINT NOT NULL REFERENCES users (id),
    updated_by             BIGINT NOT NULL REFERENCES users (id),

    -- A lo sumo una anulación por tratamiento: dos simultáneas, una gana (D3).
    CONSTRAINT ux_treatment_annulment_treatment UNIQUE (treatment_id),
    CONSTRAINT fk_treatment_annulment_treatment FOREIGN KEY (organization_id, treatment_id)
        REFERENCES treatment (organization_id, id)
);

CREATE INDEX idx_treatment_annulment_organization ON treatment_annulment (organization_id);

ALTER TABLE treatment_procedure ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_procedure FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment_procedure
    USING (organization_id = current_setting('app.organization_id')::bigint);

ALTER TABLE treatment ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment
    USING (organization_id = current_setting('app.organization_id')::bigint);

ALTER TABLE treatment_annulment ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_annulment FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment_annulment
    USING (organization_id = current_setting('app.organization_id')::bigint);

-- Inmutabilidad (D2): cualquier UPDATE o DELETE se rechaza, también para el dueño de la base.
CREATE FUNCTION treatment_append_only_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% es de solo inserción: no se modifica ni se borra (ADR-0014 D4)', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_treatment_append_only
    BEFORE UPDATE OR DELETE ON treatment
    FOR EACH ROW EXECUTE FUNCTION treatment_append_only_guard();

CREATE TRIGGER trg_treatment_annulment_append_only
    BEFORE UPDATE OR DELETE ON treatment_annulment
    FOR EACH ROW EXECUTE FUNCTION treatment_append_only_guard();

-- Los DEFAULT PRIVILEGES de V6 dan SELECT, INSERT, UPDATE, DELETE: se recortan después del grant (D2).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'odontorisas_app') THEN
        EXECUTE 'GRANT SELECT, INSERT, UPDATE ON treatment_procedure TO odontorisas_app';
        EXECUTE 'REVOKE DELETE ON treatment_procedure FROM odontorisas_app';
        EXECUTE 'GRANT SELECT, INSERT ON treatment, treatment_annulment TO odontorisas_app';
        EXECUTE 'REVOKE UPDATE, DELETE ON treatment, treatment_annulment FROM odontorisas_app';
        EXECUTE 'GRANT USAGE, SELECT ON SEQUENCE treatment_procedure_id_seq, treatment_id_seq, '
            || 'treatment_annulment_id_seq TO odontorisas_app';
    END IF;
END $$;
