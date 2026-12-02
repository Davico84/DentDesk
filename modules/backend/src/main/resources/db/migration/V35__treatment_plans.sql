-- Capacidad: add-treatment-plans — el plan de tratamiento del paciente y su presupuesto (design.md D1, D2, D4).
--
--   treatment_plan        el plan: un solo vivo por paciente; su ciclo de estado
--   treatment_plan_block  el presupuesto: el bloque 1 es el original; las adendas serán bloques nuevos
--   treatment_plan_item   un acto del presupuesto: procedimiento, ubicación y precio copiado
--   treatment.plan_item_id  el tratamiento que realiza un ítem (se escribe al insertar)
--
-- Aislamiento como V34: organization_id propio, FK COMPUESTAS sin ON DELETE CASCADE, RLS forzada con
-- organization_isolation (USING rige también el INSERT). El ciclo es de estado, así que plan y bloque admiten
-- UPDATE, pero solo las transiciones de la matriz (design.md D2): triggers 55000 como V20/V22/V34, y un constraint
-- trigger diferido que exige al commit que el plan y su bloque 1 estén en estados coherentes.

CREATE TABLE treatment_plan (
    id                   BIGSERIAL PRIMARY KEY,
    organization_id      BIGINT NOT NULL REFERENCES organizations (id),
    patient_id           BIGINT NOT NULL,
    status               VARCHAR(20) NOT NULL DEFAULT 'BORRADOR' CHECK (status IN (
                             'BORRADOR', 'PRESENTADO', 'ACEPTADO', 'FINALIZADO', 'ABANDONADO', 'ANULADO')),
    copied_from_plan_id  BIGINT,

    closed_at            TIMESTAMPTZ,
    closed_by            BIGINT REFERENCES users (id),
    close_reason         VARCHAR(500),

    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by           BIGINT NOT NULL REFERENCES users (id),
    updated_by           BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_treatment_plan_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_treatment_plan_patient FOREIGN KEY (organization_id, patient_id)
        REFERENCES patients (organization_id, id),
    CONSTRAINT fk_treatment_plan_copied_from FOREIGN KEY (organization_id, copied_from_plan_id)
        REFERENCES treatment_plan (organization_id, id),

    -- Cerrado ⇔ quién y cuándo; abandonado ⇔ motivo.
    CONSTRAINT treatment_plan_closed_coherent CHECK (
        (status IN ('FINALIZADO', 'ABANDONADO', 'ANULADO')) = (closed_at IS NOT NULL AND closed_by IS NOT NULL)
    ),
    CONSTRAINT treatment_plan_abandon_reason CHECK (
        status <> 'ABANDONADO' OR (close_reason IS NOT NULL AND btrim(close_reason) <> '')
    ),
    CONSTRAINT treatment_plan_reason_not_blank CHECK (close_reason IS NULL OR btrim(close_reason) <> '')
);

-- Un solo plan vivo por paciente, también ante dos creaciones simultáneas (design.md D1).
CREATE UNIQUE INDEX ux_treatment_plan_live ON treatment_plan (patient_id)
    WHERE status IN ('BORRADOR', 'PRESENTADO', 'ACEPTADO');
CREATE INDEX idx_treatment_plan_organization ON treatment_plan (organization_id);
CREATE INDEX idx_treatment_plan_patient ON treatment_plan (patient_id, created_at);

CREATE TABLE treatment_plan_block (
    id                     BIGSERIAL PRIMARY KEY,
    organization_id        BIGINT NOT NULL REFERENCES organizations (id),
    plan_id                BIGINT NOT NULL,
    number                 SMALLINT NOT NULL CHECK (number >= 1),
    status                 VARCHAR(20) NOT NULL DEFAULT 'BORRADOR'
                               CHECK (status IN ('BORRADOR', 'PRESENTADO', 'ACEPTADO', 'ANULADO')),

    presented_at           TIMESTAMPTZ,
    presented_by           BIGINT REFERENCES users (id),

    -- Aceptación firmada por el profesional (ADR-0016 D1) y monto aprobado, fijados una vez.
    accepted_at            TIMESTAMPTZ,
    accepted_by            BIGINT REFERENCES users (id),
    signer_full_name       VARCHAR(120),
    signer_cop_number      VARCHAR(10),
    signer_licensed_until  DATE,
    approved_amount        NUMERIC(12, 2) CHECK (approved_amount IS NULL OR approved_amount >= 0),

    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by             BIGINT NOT NULL REFERENCES users (id),
    updated_by             BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_treatment_plan_block_org_id UNIQUE (organization_id, id),
    CONSTRAINT ux_treatment_plan_block_number UNIQUE (plan_id, number),
    CONSTRAINT fk_treatment_plan_block_plan FOREIGN KEY (organization_id, plan_id)
        REFERENCES treatment_plan (organization_id, id),

    -- Presentado ⇔ quién y cuándo (un bloque anulado desde presentado lo conserva).
    CONSTRAINT treatment_plan_block_presented_coherent CHECK (
        (presented_at IS NULL) = (presented_by IS NULL)
        AND (status <> 'BORRADOR' OR presented_at IS NULL)
        AND (status NOT IN ('PRESENTADO', 'ACEPTADO') OR presented_at IS NOT NULL)
    ),
    -- Aceptado ⇔ firma completa y monto.
    CONSTRAINT treatment_plan_block_accepted_coherent CHECK (
        (status = 'ACEPTADO') = (accepted_at IS NOT NULL AND accepted_by IS NOT NULL AND signer_full_name IS NOT NULL
            AND signer_cop_number IS NOT NULL AND signer_licensed_until IS NOT NULL AND approved_amount IS NOT NULL)
        AND (status = 'ACEPTADO' OR (accepted_at IS NULL AND accepted_by IS NULL AND signer_full_name IS NULL
            AND signer_cop_number IS NULL AND signer_licensed_until IS NULL AND approved_amount IS NULL))
    )
);

CREATE INDEX idx_treatment_plan_block_organization ON treatment_plan_block (organization_id);

CREATE TABLE treatment_plan_item (
    id                BIGSERIAL PRIMARY KEY,
    organization_id   BIGINT NOT NULL REFERENCES organizations (id),
    block_id          BIGINT NOT NULL,
    procedure_id      BIGINT NOT NULL,

    -- Copia del tarifario al agregar: un cambio posterior del tarifario no la altera.
    procedure_name    VARCHAR(150) NOT NULL CHECK (btrim(procedure_name) <> ''),
    procedure_code    VARCHAR(30) CHECK (procedure_code IS NULL OR btrim(procedure_code) <> ''),
    price             NUMERIC(10, 2) NOT NULL CHECK (price >= 0),

    location_kind     VARCHAR(20) NOT NULL CHECK (location_kind IN ('GENERAL', 'TOOTH', 'TOOTH_RANGE')),
    teeth             SMALLINT[] NOT NULL DEFAULT '{}',
    surfaces          VARCHAR(1)[] NOT NULL DEFAULT '{}',
    position          INTEGER NOT NULL CHECK (position >= 0),

    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by        BIGINT NOT NULL REFERENCES users (id),
    updated_by        BIGINT NOT NULL REFERENCES users (id),

    CONSTRAINT ux_treatment_plan_item_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_treatment_plan_item_block FOREIGN KEY (organization_id, block_id)
        REFERENCES treatment_plan_block (organization_id, id),
    CONSTRAINT fk_treatment_plan_item_procedure FOREIGN KEY (organization_id, procedure_id)
        REFERENCES treatment_procedure (organization_id, id),

    -- Ubicación: mismas reglas que treatment (V34).
    CONSTRAINT treatment_plan_item_teeth_no_nulls CHECK (array_position(teeth, NULL) IS NULL),
    CONSTRAINT treatment_plan_item_surfaces_no_nulls CHECK (array_position(surfaces, NULL) IS NULL),
    CONSTRAINT treatment_plan_item_teeth_valid_fdi CHECK (teeth <@ ARRAY[
        11, 12, 13, 14, 15, 16, 17, 18, 21, 22, 23, 24, 25, 26, 27, 28,
        31, 32, 33, 34, 35, 36, 37, 38, 41, 42, 43, 44, 45, 46, 47, 48,
        51, 52, 53, 54, 55, 61, 62, 63, 64, 65, 71, 72, 73, 74, 75, 81, 82, 83, 84, 85]::SMALLINT[]),
    CONSTRAINT treatment_plan_item_surfaces_valid CHECK (surfaces <@ ARRAY['M', 'D', 'V', 'P', 'L', 'O', 'I']::VARCHAR(1)[]),
    CONSTRAINT treatment_plan_item_teeth_distinct CHECK (array_has_no_duplicates(teeth)),
    CONSTRAINT treatment_plan_item_surfaces_distinct CHECK (array_has_no_duplicates(surfaces)),
    CONSTRAINT treatment_plan_item_location_coherent CHECK (
        (location_kind = 'GENERAL' AND cardinality(teeth) = 0 AND cardinality(surfaces) = 0)
        OR (location_kind = 'TOOTH' AND cardinality(teeth) = 1)
        OR (location_kind = 'TOOTH_RANGE' AND cardinality(teeth) >= 2 AND cardinality(surfaces) = 0)
    )
);

CREATE INDEX idx_treatment_plan_item_organization ON treatment_plan_item (organization_id);
CREATE INDEX idx_treatment_plan_item_block ON treatment_plan_item (block_id, position);

-- El tratamiento que realiza un ítem (design.md D4). Se escribe al insertar: no rompe el solo-inserción de V34.
-- NOT VALID, como V30: validar la FK recorrería las filas existentes de treatment, y con FORCE ROW LEVEL SECURITY eso
-- corre bajo la política también para el dueño no superusuario de Neon, que en la migración no tiene
-- app.organization_id (la trampa del deploy #89). No se pierde nada: la columna recién creada es NULL en toda fila
-- existente, así que la FK ya se cumple, y PostgreSQL la exige en todo INSERT nuevo.
ALTER TABLE treatment ADD COLUMN plan_item_id BIGINT;
ALTER TABLE treatment ADD CONSTRAINT fk_treatment_plan_item FOREIGN KEY (organization_id, plan_item_id)
    REFERENCES treatment_plan_item (organization_id, id) NOT VALID;
CREATE INDEX idx_treatment_plan_item ON treatment (plan_item_id) WHERE plan_item_id IS NOT NULL;

ALTER TABLE treatment_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_plan FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment_plan
    USING (organization_id = current_setting('app.organization_id')::bigint);

ALTER TABLE treatment_plan_block ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_plan_block FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment_plan_block
    USING (organization_id = current_setting('app.organization_id')::bigint);

ALTER TABLE treatment_plan_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_plan_item FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_isolation ON treatment_plan_item
    USING (organization_id = current_setting('app.organization_id')::bigint);

-- ---------------------------------------------------------------------------------------------------------------------
-- Matriz de transiciones (design.md D2)
-- ---------------------------------------------------------------------------------------------------------------------

CREATE FUNCTION treatment_plan_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Un plan de tratamiento no se borra: se anula (add-treatment-plans D2)' USING ERRCODE = '55000';
    END IF;
    IF OLD.status IN ('FINALIZADO', 'ABANDONADO', 'ANULADO') THEN
        RAISE EXCEPTION 'El plan % está cerrado (%): no se modifica', OLD.id, OLD.status USING ERRCODE = '55000';
    END IF;
    IF NEW.organization_id <> OLD.organization_id OR NEW.patient_id <> OLD.patient_id
            OR NEW.copied_from_plan_id IS DISTINCT FROM OLD.copied_from_plan_id THEN
        RAISE EXCEPTION 'El plan % no cambia de clínica, de paciente ni de origen', OLD.id USING ERRCODE = '55000';
    END IF;
    IF NEW.status <> OLD.status AND NOT (
            (OLD.status = 'BORRADOR' AND NEW.status IN ('PRESENTADO', 'ANULADO'))
            OR (OLD.status = 'PRESENTADO' AND NEW.status IN ('ACEPTADO', 'ANULADO'))
            OR (OLD.status = 'ACEPTADO' AND NEW.status IN ('FINALIZADO', 'ABANDONADO'))) THEN
        RAISE EXCEPTION 'Transición no admitida del plan %: % → %', OLD.id, OLD.status, NEW.status
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_treatment_plan_guard
    BEFORE UPDATE OR DELETE ON treatment_plan
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_guard();

CREATE FUNCTION treatment_plan_block_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Un presupuesto no se borra (add-treatment-plans D2)' USING ERRCODE = '55000';
    END IF;
    IF NEW.organization_id <> OLD.organization_id OR NEW.plan_id <> OLD.plan_id OR NEW.number <> OLD.number THEN
        RAISE EXCEPTION 'El presupuesto % no cambia de plan ni de número', OLD.id USING ERRCODE = '55000';
    END IF;
    IF OLD.status IN ('ACEPTADO', 'ANULADO') THEN
        RAISE EXCEPTION 'El presupuesto % está % : no se modifica', OLD.id, OLD.status USING ERRCODE = '55000';
    END IF;
    IF OLD.status = 'PRESENTADO' AND (
            NEW.status NOT IN ('ACEPTADO', 'ANULADO')
            OR NEW.presented_at IS DISTINCT FROM OLD.presented_at
            OR NEW.presented_by IS DISTINCT FROM OLD.presented_by) THEN
        RAISE EXCEPTION 'El presupuesto % está presentado: solo se acepta o se anula', OLD.id USING ERRCODE = '55000';
    END IF;
    IF OLD.status = 'BORRADOR' AND NEW.status NOT IN ('BORRADOR', 'PRESENTADO', 'ANULADO') THEN
        RAISE EXCEPTION 'Transición no admitida del presupuesto %: % → %', OLD.id, OLD.status, NEW.status
            USING ERRCODE = '55000';
    END IF;
    -- Un presupuesto que sigue en borrador o se anula sin haberse presentado no trae datos de presentación: solo
    -- BORRADOR → PRESENTADO los fija (la matriz de design.md D2).
    IF OLD.status = 'BORRADOR' AND NEW.status IN ('BORRADOR', 'ANULADO')
            AND (NEW.presented_at IS NOT NULL OR NEW.presented_by IS NOT NULL) THEN
        RAISE EXCEPTION 'El presupuesto % no se presentó: no lleva fecha ni autor de presentación', OLD.id
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_treatment_plan_block_guard
    BEFORE UPDATE OR DELETE ON treatment_plan_block
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_block_guard();

-- Un ítem solo se agrega, cambia o quita mientras su presupuesto está en borrador.
CREATE FUNCTION treatment_plan_item_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    frozen BIGINT;
BEGIN
    SELECT b.id INTO frozen
      FROM treatment_plan_block b
     WHERE b.status <> 'BORRADOR'
       AND b.id IN (
           CASE WHEN TG_OP <> 'INSERT' THEN OLD.block_id END,
           CASE WHEN TG_OP <> 'DELETE' THEN NEW.block_id END)
     LIMIT 1;
    IF frozen IS NOT NULL THEN
        RAISE EXCEPTION 'El presupuesto % ya no está en borrador: sus ítems no cambian', frozen USING ERRCODE = '55000';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_treatment_plan_item_guard
    BEFORE INSERT OR UPDATE OR DELETE ON treatment_plan_item
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_item_guard();

-- Coherencia plan ↔ bloque 1, comprobada al commit (crear el plan y su bloque 1 en una transacción pasa).
CREATE FUNCTION treatment_plan_check_pair(the_plan BIGINT) RETURNS void
    LANGUAGE plpgsql AS $$
DECLARE
    plan_status VARCHAR(20);
    block_status VARCHAR(20);
BEGIN
    SELECT p.status, b.status INTO plan_status, block_status
      FROM treatment_plan p
      LEFT JOIN treatment_plan_block b ON b.plan_id = p.id AND b.number = 1
     WHERE p.id = the_plan;
    IF plan_status IS NULL THEN
        RETURN;
    END IF;
    IF block_status IS NULL THEN
        RAISE EXCEPTION 'El plan % no tiene su presupuesto original', the_plan USING ERRCODE = '55000';
    END IF;
    IF NOT ((plan_status = block_status AND plan_status IN ('BORRADOR', 'PRESENTADO', 'ACEPTADO', 'ANULADO'))
            OR (plan_status IN ('FINALIZADO', 'ABANDONADO') AND block_status = 'ACEPTADO')) THEN
        RAISE EXCEPTION 'El plan % (%) y su presupuesto original (%) no son coherentes', the_plan, plan_status,
            block_status USING ERRCODE = '55000';
    END IF;
END;
$$;

-- Un disparador por tabla: plpgsql resuelve NEW.<columna> aunque esté en una rama que no se toma.
CREATE FUNCTION treatment_plan_pair_from_plan() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    PERFORM treatment_plan_check_pair(NEW.id);
    RETURN NULL;
END;
$$;

CREATE FUNCTION treatment_plan_pair_from_block() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    PERFORM treatment_plan_check_pair(NEW.plan_id);
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_treatment_plan_pair
    AFTER INSERT OR UPDATE ON treatment_plan
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_pair_from_plan();

CREATE CONSTRAINT TRIGGER trg_treatment_plan_block_pair
    AFTER INSERT OR UPDATE ON treatment_plan_block
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_pair_from_block();

-- Un tratamiento sin anular por ítem, del mismo paciente y procedimiento, de un plan aceptado (design.md D4). El
-- FOR UPDATE del ítem serializa dos inserciones del mismo ítem, vengan del servicio o de una conexión directa.
CREATE FUNCTION treatment_plan_item_realization_guard() RETURNS trigger
    LANGUAGE plpgsql AS $$
DECLARE
    item_procedure BIGINT;
    item_patient BIGINT;
    item_plan_status VARCHAR(20);
    item_block_status VARCHAR(20);
BEGIN
    IF NEW.plan_item_id IS NULL THEN
        RETURN NEW;
    END IF;
    PERFORM 1 FROM treatment_plan_item WHERE id = NEW.plan_item_id FOR UPDATE;
    SELECT i.procedure_id, p.patient_id, p.status, b.status
      INTO item_procedure, item_patient, item_plan_status, item_block_status
      FROM treatment_plan_item i
      JOIN treatment_plan_block b ON b.id = i.block_id
      JOIN treatment_plan p ON p.id = b.plan_id
     WHERE i.id = NEW.plan_item_id;
    IF item_plan_status IS DISTINCT FROM 'ACEPTADO' OR item_block_status IS DISTINCT FROM 'ACEPTADO' THEN
        RAISE EXCEPTION 'El ítem % no es de un plan aceptado', NEW.plan_item_id USING ERRCODE = '55000';
    END IF;
    IF item_patient <> NEW.patient_id THEN
        RAISE EXCEPTION 'El ítem % es del plan de otro paciente', NEW.plan_item_id USING ERRCODE = '55000';
    END IF;
    IF item_procedure <> NEW.procedure_id THEN
        RAISE EXCEPTION 'El procedimiento no coincide con el del ítem %', NEW.plan_item_id USING ERRCODE = '55000';
    END IF;
    IF EXISTS (
        SELECT 1 FROM treatment t
         WHERE t.plan_item_id = NEW.plan_item_id
           AND NOT EXISTS (SELECT 1 FROM treatment_annulment a WHERE a.treatment_id = t.id)) THEN
        RAISE EXCEPTION 'El ítem % ya está realizado', NEW.plan_item_id USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_treatment_plan_item_realization
    BEFORE INSERT ON treatment
    FOR EACH ROW EXECUTE FUNCTION treatment_plan_item_realization_guard();

-- Plan y presupuesto no se borran; un ítem sí, mientras su presupuesto está en borrador (design.md D2).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'odontorisas_app') THEN
        EXECUTE 'GRANT SELECT, INSERT, UPDATE ON treatment_plan, treatment_plan_block TO odontorisas_app';
        EXECUTE 'REVOKE DELETE ON treatment_plan, treatment_plan_block FROM odontorisas_app';
        EXECUTE 'GRANT SELECT, INSERT, UPDATE, DELETE ON treatment_plan_item TO odontorisas_app';
        EXECUTE 'GRANT USAGE, SELECT ON SEQUENCE treatment_plan_id_seq, treatment_plan_block_id_seq, '
            || 'treatment_plan_item_id_seq TO odontorisas_app';
    END IF;
END $$;
