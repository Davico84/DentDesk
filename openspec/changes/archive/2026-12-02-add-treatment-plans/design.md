## Context

Motivación y alcance: ver `proposal.md`. Lo construido que este change reutiliza:

- **`treatments`** (`add-treatments`): tarifario `treatment_procedure`, tratamiento de solo inserción con anulación como
  asiento aparte (estado derivado), validación de ubicación (`TreatmentLocation` + `common.FdiTooth`), firma con
  `ClinicalCapacityService.require()` y puerta de lectura con `current()` → `ClinicalCapacityRequiredException.toRead`.
- **Gate**: `ClinicalHistoryService.getEnablementStatus` (`enabledForTreatment`).
- **Patrones de base**: índice único parcial (`ux_consultation_note_open`), triggers de sellado `55000` (V20/V22/V34),
  FK compuestas por clínica, RLS forzada, inventario `TenantTableClassification` (`ADR-0022`).
- **Límites** (`ADR-0021`): hoy `treatment → clinicalhistory, consultationnote, patient, staff`.

## Goals / Non-Goals

**Goals:**
- El presupuesto presentado es inalterable en la base, no solo en el servicio.
- El avance (ítem realizado o pendiente) nunca se desincroniza de los tratamientos: se deriva.
- El modelo de bloques soporta las adendas de `update-treatment-plans` sin migrar datos.
- Lo que leerá el `dashboard` queda guardado: estado del plan, fechas de presentación y aceptación, monto aprobado.

**Non-Goals:**
- Adendas, varios planes vivos, descuento global, impresión del presupuesto, firma del paciente (ver proposal).

## Decisions

### D1 — Tres tablas: plan, bloque e ítem

**`treatment_plan`**: `organization_id`, `patient_id`, `status` (`BORRADOR`/`PRESENTADO`/`ACEPTADO`/`FINALIZADO`/
`ABANDONADO`/`ANULADO`), cierre (`closed_at`, `closed_by`, `close_reason`; motivo obligatorio si `ABANDONADO`),
`copied_from_plan_id` (nullable), autoría. Índice único parcial `(patient_id) WHERE status IN ('BORRADOR',
'PRESENTADO','ACEPTADO')`: un solo plan vivo, también ante dos creaciones simultáneas (la violación `23505` se traduce
a `409` con el id del plan vivo).

**`treatment_plan_block`** (el presupuesto): `plan_id`, `number` (1 = original; las adendas serán 2, 3…), `status`
(`BORRADOR`/`PRESENTADO`/`ACEPTADO`/`ANULADO`), `presented_at/by`, `accepted_at`, firma de la aceptación
(`accepted_by` + nombre, COP y "habilitado hasta", como `Signature`), `approved_amount` (fijado al aceptar),
`UNIQUE (plan_id, number)`.

**`treatment_plan_item`**: `block_id`, `procedure_id` + copia de nombre, código y precio, `location_kind`, `teeth`,
`surfaces` (mismos `CHECK` que `treatment` en V34), `position` (orden de presentación).

- El **estado del plan** se guarda (es su ciclo); el del **bloque 1** se mueve con él mientras el plan está vivo y queda
  `ACEPTADO` (o `ANULADO`) cuando el plan se cierra: la correspondencia exacta está en la tabla de D2.
  El monto aprobado del plan es la suma de los `approved_amount` de sus bloques aceptados: hoy uno; con adendas, varios.
- **Alternativa descartada — presupuesto como columnas del plan**: obligaría a migrar el día de las adendas.
- **Alternativa descartada — estado del ítem guardado**: se desincroniza al anular un tratamiento; se deriva (D4).

### D2 — Inmutabilidad y matriz de transiciones en la base

El ciclo es de estado (las filas de plan y bloque se actualizan), así que no alcanza con revocar `UPDATE`: la base
admite solo lo que el ciclo admite.

| Estado del plan | Bloque 1 | Pasa a | Columnas que fija la transición |
|---|---|---|---|
| `BORRADOR` | `BORRADOR` | `PRESENTADO` / `ANULADO` | `presented_at/by` en el bloque · `closed_*` (+ motivo opcional) |
| `PRESENTADO` | `PRESENTADO` | `ACEPTADO` / `ANULADO` | firma y `approved_amount` en el bloque · `closed_*` |
| `ACEPTADO` | `ACEPTADO` | `FINALIZADO` / `ABANDONADO` | `closed_*` (motivo obligatorio si abandona) |
| `FINALIZADO` / `ABANDONADO` | `ACEPTADO` | ninguno | ninguna: plan inmutable; el bloque sigue `ACEPTADO` |
| `ANULADO` | `ANULADO` (si se anuló en `BORRADOR` o `PRESENTADO`) | ninguno | ninguna: plan y bloque inmutables |

- **`treatment_plan`**: trigger `BEFORE UPDATE` que rechaza (`55000`) cualquier salto fuera de la tabla, cualquier
  cambio de `organization_id`, `patient_id` o `copied_from_plan_id`, y cualquier cambio en un plan cerrado.
- **`treatment_plan_block`**: trigger `BEFORE UPDATE`: `plan_id` y `number` nunca cambian; fuera de `BORRADOR` solo se
  admite `PRESENTADO` → `ACEPTADO`/`ANULADO`, y `presented_*`, la firma y `approved_amount` se fijan una vez y no se
  reescriben.
- **`treatment_plan_item`**: trigger `BEFORE INSERT OR UPDATE OR DELETE` que rechaza si el bloque no está en
  `BORRADOR` (patrón "hijo de un sellado" de V22). Mientras el bloque está en borrador, **`DELETE` del ítem es
  legítimo** (quitar un ítem del presupuesto): el rol de la aplicación conserva `DELETE` solo en esta tabla.
- **Coherencia plan ↔ bloque 1**: `CONSTRAINT TRIGGER … DEFERRABLE INITIALLY DEFERRED` en las dos tablas que, al
  confirmar la transacción, exige el par de estados de las columnas 1 y 2: `BORRADOR`↔`BORRADOR`,
  `PRESENTADO`↔`PRESENTADO`, `ACEPTADO`/`FINALIZADO`/`ABANDONADO`↔`ACEPTADO` y `ANULADO`↔`ANULADO`, y que todo plan tenga
  su bloque 1. Al ser diferido, crear el plan y su bloque 1 en la misma transacción pasa: se comprueba al commit, cuando
  ya existen los dos. Una escritura que cambie el plan sin su bloque (o al revés) falla al hacer commit. Los bloques de
  adenda (`number` ≥ 2) no entran en este par: su ciclo es propio (`update-treatment-plans`).
- **`REVOKE DELETE`** en `treatment_plan` y `treatment_plan_block`: un plan se anula, no se borra.

### D3 — Ciclo bajo bloqueo de fila

Toda transición toma el plan con `SELECT … FOR UPDATE`, comprueba el estado y escribe: dos transiciones simultáneas se
serializan y la segunda ve el estado nuevo (`409`). Presentar exige ≥ 1 ítem; aceptar exige `PRESENTADO` y
`ClinicalCapacityService.require()` primero (firma); finalizar exige todos los ítems realizados (D4); abandonar exige
`ACEPTADO` y motivo (un plan no aceptado se anula). Las transiciones guardan quién y cuándo.

**Finalizar es manual** (cambia el default "automático" del explore): si se finalizara al registrar el último
tratamiento, `treatments` tendría que escribir en el plan, y anular ese tratamiento obligaría a reabrir un plan
finalizado, lo que puede chocar con el plan vivo único si ya se abrió otro. Manual, con el botón habilitado cuando no
queda nada pendiente, evita los dos problemas. Anular el tratamiento de un plan ya finalizado deja ese ítem pendiente
en un plan cerrado: queda como histórico, igual que en uno abandonado.

### D4 — Ítem realizado: el tratamiento apunta al ítem

- `treatment` gana `plan_item_id` (nullable, FK compuesta `(organization_id, plan_item_id)`), escrita al insertar: no
  rompe el solo-inserción de V34.
- Al registrar con `planItemId`, `TreatmentService` (después de `require()`) llama a
  `TreatmentPlanService.lockRealizableItem(patientId, itemId, procedureId)`, que toma el ítem con `FOR UPDATE`, exige
  plan `ACEPTADO` del mismo paciente, mismo procedimiento y ningún tratamiento enlazado sin anular. El bloqueo del ítem
  serializa dos "Realizar" simultáneos: el segundo ve el tratamiento del primero y recibe `409`.
- El estado del ítem y los montos realizado/pendiente se calculan con una consulta sobre `treatment` y
  `treatment_annulment` (realizado = existe un tratamiento con ese `plan_item_id` sin anulación).
- **La invariante es de datos, no solo de la aplicación**: un trigger `BEFORE INSERT` en `treatment`, cuando
  `plan_item_id` no es nulo, toma el ítem con `FOR UPDATE` y rechaza (`55000`) si su plan no está `ACEPTADO`, si el
  plan es de **otro paciente** (`treatment.patient_id` ≠ `treatment_plan.patient_id`), si el procedimiento no coincide
  o si ya existe un tratamiento con ese ítem sin anulación. El bloqueo serializa dos
  inserciones del mismo ítem, vengan del servicio o de una conexión directa; en `READ COMMITTED` la comprobación que
  sigue al bloqueo ve la inserción ya confirmada de la otra. Orden de bloqueos fijo en todas las rutas: ítem → comprobación
  de tratamientos; el servicio toma el mismo ítem antes de insertar (el `FOR UPDATE` del trigger, en la misma
  transacción, es reentrante) y la anulación de un tratamiento no bloquea el ítem, así que no hay orden inverso que
  pueda interbloquear. El servicio repite las comprobaciones para responder `409`/
  `400` con su `errorType`; el trigger es la red.
- **Alternativa descartada — índice único parcial en `treatment(plan_item_id)`**: "sin anular" vive en otra tabla
  (`treatment_annulment`) y un índice no puede mirarla.

### D5 — Dominio `treatmentplan` y aristas

Backend: paquete `service.treatmentplan`, con `ALLOWED`: `"treatmentplan" → clinicalhistory, patient, staff`. La
arista nueva va en un solo sentido: `"treatment"` gana `treatmentplan` (valida el ítem al registrar, D4). Para que el
plan **no** dependa de `service.treatment` (sería un ciclo):
- `TreatmentLocation` (validación de ubicación) pasa a `common`, como `FdiTooth`: la usan los dos dominios.
- El plan lee el tarifario con `TreatmentProcedureRepository` y el avance con `TreatmentRepository`/
  `TreatmentAnnulmentRepository`: son persistencia, no dominios de servicio, igual que la nota ya lee el repositorio de
  citas.
- La excepción de ubicación inválida (`InvalidTreatmentException`) se generaliza o se duplica en el dominio del plan;
  se decide en el apply con ArchUnit en verde.

Frontend: módulo `treatment-plans` con `ALLOWED: ["patients", "staff", "treatments"]`: reutiliza el diálogo de registrar
de `treatments` con valores precargados y `planItemId`. `treatments` no importa de `treatment-plans`.

### D6 — Copiar a un plan nuevo

`POST /treatment-plans` acepta `copyFromPlanId` (de un plan `ANULADO` o `ABANDONADO` del mismo paciente): el nuevo plan
nace en `BORRADOR` con copias de los ítems —de un anulado, todos; de uno abandonado, **solo los pendientes**, porque lo
realizado no se vuelve a presupuestar— (procedimiento, ubicación y **precio del ítem original**, no del tarifario). Sin
nada que copiar se rechaza (`400`) y la interfaz no ofrece el botón;
copiar un ítem cuyo procedimiento ya está desactivado se permite, y el aviso aparece en el editor. Guarda
`copied_from_plan_id`.

### D7 — API

- `GET /api/patients/{patientId}/treatment-plans` → `{ current, history[] }` con bloques, ítems (estado derivado y
  tratamiento enlazado), montos aprobado/realizado/pendiente y `enabledForTreatment`.
- `POST …/treatment-plans` (`copyFromPlanId` opcional) · `POST …/{planId}/items` · `PUT …/{planId}/items/{itemId}` ·
  `DELETE …/{planId}/items/{itemId}` (solo en borrador; el trigger de D2 lo impide después).
- `POST …/{planId}/present` · `/accept` · `/annul` (`{ reason? }`) · `/finalize` · `/abandon` (`{ reason }`).
- `RegisterTreatmentRequest` gana `planItemId` opcional (D4).
- Errores RFC 9457 con `errorType` propio: plan vivo existente (`409`, con `currentPlanId`), transición no admitida
  (`409`, con el estado actual), presupuesto vacío, ítems pendientes al finalizar (`409`, con cuántos), ítem no
  realizable o ya realizado (`409`), procedimiento distinto del ítem (`400`). Lectura sin capacidad: `403` con motivo.

### D8 — Frontend

- **Plan de tratamiento** en la ficha del paciente (`/patients/:id/treatment-plan`): el plan vivo con su presupuesto
  (ítems con ubicación legible y precio, total), las acciones según el estado y, debajo, el historial colapsado.
- **Borrador**: editor de ítems (agregar con el mismo selector de procedimiento y ubicación que el registro de
  tratamientos, editar precio, quitar), "Presentar".
- **Presentado**: "Registrar aceptación" (confirmación con el monto) y "Anular"; "Copiar a un plan nuevo" en los
  anulados y abandonados.
- **Aceptado**: avance (aprobado/realizado/pendiente, barra), cada ítem con su estado y "Realizar" en los pendientes;
  "Finalizar" habilitado sin pendientes; "Abandonar" con motivo.
- Sin capacidad clínica: el mismo acceso denegado con motivo que en tratamientos. Acciones de fila con el
  `RowActionsMenu` de `core` (#166).

## Risks / Trade-offs

- **Finalizar manual** → un plan puede quedar `ACEPTADO` con todo realizado si nadie lo finaliza. Mitigación: el plan
  muestra "Todo realizado · Finalizar" de forma destacada; el `dashboard` puede contarlos aparte.
- **Ítem pendiente en un plan cerrado** tras anular su tratamiento → aceptado como histórico (D3).
- **Plan vivo único** → ortodoncia en paralelo va en el mismo plan. Aceptado para el MVP (ver proposal).
- **Copia con procedimiento desactivado** → el borrador puede tener un ítem cuyo procedimiento ya no se ofrece; se
  avisa en el editor y se puede quitar.
- **Sin firma del paciente** → la aceptación es la palabra del profesional. Igual que el consentimiento, bloquea el
  primer paciente real.

## Migration Plan

- Migración `V35__treatment_plans.sql`: tres tablas, índices (único parcial del plan vivo, `UNIQUE (plan_id, number)`),
  `CHECK` de ubicación y de coherencia de estado (aceptado ⇔ firma y monto; abandonado ⇔ motivo), FK compuestas, RLS
  forzada, triggers y constraint trigger diferido de D2, `REVOKE DELETE` en plan y bloque, y `ALTER TABLE treatment
  ADD COLUMN plan_item_id` con su FK compuesta y el trigger de D4.
  Agregar una columna nullable a `treatment` no dispara el trigger de solo inserción (es DDL, no `UPDATE`).
- Sin datos que migrar. Corre con el dueño no superusuario en Neon: solo crea objetos.
- La FK `treatment.plan_item_id` se agrega `NOT VALID` (como V30): validarla recorrería `treatment`, y con `FORCE ROW
  LEVEL SECURITY` eso corre bajo la política también para el dueño de Neon, sin `app.organization_id` (lo detectó
  `MigrationsAsNonSuperuserOwnerIT` en el apply). La columna nueva es `NULL` en toda fila existente, así que la FK ya
  se cumple; PostgreSQL la exige en todo `INSERT` nuevo.
