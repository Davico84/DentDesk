## 1. Base de datos

- [x] 1.1 `V35__treatment_plans.sql` (design.md D1, D2, Migration Plan): `treatment_plan`, `treatment_plan_block`, `treatment_plan_item` con `NOT NULL`, `UNIQUE (organization_id, id)`, FK compuestas sin `ON DELETE CASCADE`, índice único parcial del plan vivo, `UNIQUE (plan_id, number)`, `CHECK` de ubicación (como V34) y de coherencia de estado (aceptado ⇔ firma y monto; abandonado ⇔ motivo), RLS forzada, triggers de la matriz de transiciones e inmutabilidad `55000` y constraint trigger diferido plan ↔ bloque 1 (design.md D2), `REVOKE DELETE` solo en plan y bloque; `ALTER TABLE treatment ADD COLUMN plan_item_id` con FK compuesta y trigger `BEFORE INSERT` de un tratamiento sin anular por ítem (D4). Verifica: `mvn verify` levanta Flyway
- [x] 1.2 Declarar las tres tablas en la lista 1 de `TenantTableClassification.DECLARED` y, si hace falta, mantener el `REVOKE` en `AbstractRlsIntegrationTest` (`ADR-0022`). Verifica: `TenantTableInventoryIT` en verde
- [x] 1.3 IT de aislamiento e invariantes (SQL directo como rol de la aplicación): RLS por clínica e `INSERT` con otra clínica rechazado; FK compuestas (plan de paciente ajeno, ítem de procedimiento ajeno, tratamiento con ítem de otra clínica); el índice parcial rechaza un segundo plan vivo y acepta uno tras cerrar el anterior; `CHECK` de ubicación y de coherencia; `DELETE` revocado en plan y bloque
- [x] 1.4 IT de la matriz de transiciones (D2): cada transición admitida de la tabla pasa (incluido `ABANDONADO` desde `ACEPTADO`) y cada salto no admitido falla (`BORRADOR` → `ACEPTADO`, `PRESENTADO` → `FINALIZADO`, `ABANDONADO` → `ACEPTADO`, `BORRADOR`/`PRESENTADO` → `ABANDONADO`); crear el plan y su bloque 1 en la misma transacción pasa (el constraint trigger diferido no la rechaza) y un plan sin bloque 1 falla al confirmar; cambiar el plan sin su bloque 1 (o al revés) falla al confirmar; al finalizar o abandonar el bloque 1 queda `ACEPTADO` y al anular queda `ANULADO`; en un bloque presentado no cambian `presented_*`, firma ni `approved_amount`, ni `plan_id`/`number`; un plan cerrado no admite ningún `UPDATE`
- [x] 1.5 IT de ítems (D2): en un bloque en borrador se insertan, actualizan y **borran** ítems; en uno presentado o aceptado las tres operaciones fallan (`55000`)
- [x] 1.6 IT del trigger de `treatment` (D4): `INSERT` directo de un segundo tratamiento sin anular con el mismo ítem falla; tras anular el primero, se acepta; ítem de plan no aceptado, de otro procedimiento o de un plan de **otro paciente** de la misma clínica falla; dos inserciones directas simultáneas del mismo ítem (pool propio) → una sola
- [x] 1.7 IT de extensión (adendas sin migración): sobre un plan aceptado se inserta un bloque `number = 2` en `BORRADOR` con sus ítems, se presenta y se acepta por SQL, y el monto aprobado del plan (suma de bloques aceptados) lo incluye; el bloque 1 no cambia

## 2. Backend: plan y presupuesto

- [x] 2.1 Mover `TreatmentLocation` a `common` (y resolver su excepción, design.md D5) sin cambiar el comportamiento de `treatments`. Verifica: tests de `treatments` en verde
- [x] 2.2 Entidades `TreatmentPlan`, `TreatmentPlanBlock`, `TreatmentPlanItem`, enums de estado, repositorios (plan vivo del paciente, historial, `FOR UPDATE` del plan y del ítem)
- [x] 2.3 `TreatmentPlanService`: crear (capacidad → paciente activo → Historia sellada → plan vivo único con `23505` → `409` con `currentPlanId`; `copyFromPlanId`, D6), agregar/editar/quitar ítems en borrador (procedimiento activo, ubicación, precio copiado y ajustable). Tests de "Crear el plan del paciente" (incluida la carrera de dos creaciones con pool propio) e "Ítems del presupuesto en borrador"
- [x] 2.4 Transiciones bajo `FOR UPDATE` (D3), con el bloque 1 según la tabla de D2 (presentar, aceptar y anular lo mueven; finalizar y abandonar lo dejan `ACEPTADO`): presentar (≥ 1 ítem), aceptar (firma con `SignerSnapshot`, `approved_amount`), anular (desde `BORRADOR`/`PRESENTADO`, motivo opcional), finalizar (sin pendientes), abandonar (solo desde `ACEPTADO`, motivo). Tests de "Presentar el presupuesto", "Aceptar o anular el presupuesto", "Finalizar o abandonar el plan" y "Acciones sobre el plan con capacidad clínica" (incluidas la carrera aceptar/anular con pool propio y abandonar un plan no aceptado → `409`)
- [x] 2.5 Avance derivado (D4): estado de cada ítem y montos aprobado/realizado/pendiente desde `treatment` y `treatment_annulment`, en planes `ACEPTADO`, `FINALIZADO` y `ABANDONADO`; sin avance en los no aceptados. Tests de "Avance del plan desde los tratamientos realizados", incluida la anulación del tratamiento de un ítem de un plan finalizado (el ítem vuelve a pendiente, el realizado baja, el plan sigue `FINALIZADO`)
- [x] 2.6 `TreatmentPlanController` (D7) con lectura bajo la puerta clínica, DTOs con `@Schema`, errores RFC 9457 nuevos. Tests webmvc/IT de "Planes del paciente solo con capacidad clínica" (plan vivo e historial, `403` sin capacidad sin datos, otra clínica → `404`), seguridad (`401`, membresía inactiva) y transiciones no admitidas por HTTP

## 3. Backend: realizar un ítem

- [x] 3.1 `planItemId` en `RegisterTreatmentRequest` y `TreatmentService.register`: tras `require()`, `TreatmentPlanService.lockRealizableItem` (D4), traduciendo el `55000` del trigger si una carrera lo alcanza. Tests de "Tratamiento realizado desde un ítem del plan" (realizar, ítem ya realizado, realizar de nuevo tras anular, plan no aceptado o de otro paciente, otro procedimiento, ubicación e importe ajustados) e IT de concurrencia con pool propio (dos "Realizar" del mismo ítem → uno enlazado y un `409`)
- [x] 3.2 `ServiceDomainBoundariesTest.ALLOWED`: `treatmentplan → clinicalhistory, patient, staff` y `treatment` gana `treatmentplan` (D5). Verifica: reglas de límites en verde, sin ciclo
- [x] 3.3 Regenerar `contracts/openapi.json` (solo agrega rutas y esquemas, `operationId` únicos). Verifica: `mvn verify` en verde

## 4. Frontend

- [x] 4.1 Regenerar el cliente orval; módulo `treatment-plans` en `eslint.config.js` (`ALLOWED: ["patients", "staff", "treatments"]`). Verifica: `eslint.boundaries.test.ts` en verde
- [x] 4.2 Hooks de React Query y schemas Zod (ítem con paridad del DTO: procedimiento, ubicación, importe ≥ 0 con dos decimales; motivo de abandono obligatorio). Tests del schema
- [x] 4.3 `PATHS.TREATMENT_PLAN` (`/patients/:id/treatment-plan`), screen de una línea, acceso desde la ficha; vista del plan vivo según su estado e historial colapsado; acceso denegado sin capacidad. Tests de visibilidad por estado y de acceso denegado
- [x] 4.4 Editor del borrador (agregar con el selector de procedimiento y ubicación, editar precio, quitar, total) y "Presentar". Tests: precio precargado y ajustable, total recalculado, presentar sin ítems bloqueado
- [x] 4.5 Presentado: "Registrar aceptación" con confirmación del monto, "Anular", "Copiar a un plan nuevo". Aceptado: avance, "Realizar" por ítem pendiente (reutiliza el diálogo de registrar de `treatments` con `planItemId` y valores precargados), "Finalizar" y "Abandonar" con motivo. Tests de cada acción y de "Realizar" enviando `planItemId`

## 5. Cierre

- [x] 5.1 `pnpm validate` y `mvn verify` en verde (CI); `openspec validate add-treatment-plans --strict`. Hecho: CI de #168 en verde (backend-verify, frontend-test, lint, e2e, codegen-drift, openspec-validate)
- [x] 5.2 Prueba manual con datos falsos en local: crear plan, ítems, presentar, aceptar, realizar ítems, anular un tratamiento y ver el ítem pendiente otra vez, finalizar; abandonar y copiar a uno nuevo; sin Historia sellada y sin capacidad. Hecho por el user el 2026-12-02: todo anduvo; de esa prueba salió #169 (copiar un abandonado toma solo lo pendiente)
- [x] 5.3 `docs/domain.md`: modelo de `treatment-plans` (plan, bloques, ítems, ciclo, avance derivado) y `treatment.plan_item_id`
- [x] 5.4 `docs/vision.md`: al marcar `treatment-plans` como construida, anotar que las adendas van en `update-treatment-plans` y que la firma del paciente va con el consentimiento

## Workflow follow-up

- Revisión de Codex del proposal/spec (prompt en el chat) y PR del propose a `dev`.
- Al archivar: sincronizar las specs (`treatment-plans` nueva, `treatments` con el requirement agregado).
