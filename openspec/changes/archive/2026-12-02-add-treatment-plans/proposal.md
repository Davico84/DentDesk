## Why

`treatments` registra lo que el odontólogo **hizo**, pero no lo que **se propuso** hacer ni lo que el paciente
**aceptó** pagar. Sin plan no hay presupuesto, ni avance del tratamiento, ni base para cobrar ni para medir
(`patient-billing`, `dashboard`). Es la segunda mitad del paso 3 del corte MVP (`docs/vision.md` §2.1, fila 8); lo
planificado vive aquí y no en `treatments` (`ADR-0012`), y el gate de información clínica completa antes de un plan lo
pide `ADR-0006`.

## What Changes

- Nueva capacidad **`treatment-plans`** (fila 8 de `docs/vision.md`): el plan de tratamiento del paciente y su
  presupuesto.
- **Un solo plan vivo por paciente** (en borrador, presentado o aceptado), garantizado en la base. Los planes cerrados
  quedan como historial.
- **Ciclo del plan**: `BORRADOR` → `PRESENTADO` → `ACEPTADO` → `FINALIZADO`, con salidas `ANULADO` (el paciente no lo
  aceptó, o se rehace) y `ABANDONADO` (con motivo; lo pendiente queda como histórico, `docs/vision.md` fase 2 punto d).
- **Ítems del presupuesto**: cada ítem es un acto —un procedimiento del tarifario activo, su ubicación en la boca
  (`GENERAL`/`PIEZA`/`RANGO`, como un tratamiento) y su precio, copiado del tarifario y ajustable mientras el plan está
  en borrador. Sin descuento global: el total es la suma de los ítems.
- **Presentar congela** el presupuesto: un plan presentado no se edita; si el paciente pide cambios, se anula y se
  copian sus ítems a un plan nuevo. **Aceptar** registra la fecha, la firma fotografiada del profesional y el monto
  aprobado (el total).
- **Bloques de presupuesto**: el presupuesto original es el bloque 1 del plan. Este change solo crea ese bloque, pero
  el modelo queda listo para que las **adendas** (`update-treatment-plans`) sean bloques nuevos sin migrar datos.
- **Realizar un ítem**: desde un plan aceptado, "Realizar" registra el tratamiento con procedimiento, ubicación y
  precio del ítem precargados y **enlazado al ítem**. El estado del ítem (`PENDIENTE`/`REALIZADO`) se **deriva** de que
  tenga un tratamiento enlazado sin anular: anular ese tratamiento lo devuelve a pendiente.
- **Finalizar** es una acción explícita, disponible cuando todos los ítems están realizados. **Abandonar** cierra un
  plan aceptado con motivo.
- Todo —crear, editar, presentar, aceptar, cerrar y **leer**— exige **capacidad clínica** (el plan dice qué se hará en
  cada pieza: dato clínico, `ADR-0016` D2/D3). Crear exige la Historia Clínica sellada (`ADR-0006`, `ADR-0011`).
- API nueva bajo `/api/patients/{patientId}/treatment-plans`; errores en RFC 9457.

## Capabilities

### New Capabilities
- `treatment-plans`: el plan de tratamiento del paciente: su presupuesto en ítems con precio, el ciclo de presentarlo,
  aceptarlo y cerrarlo, el avance derivado de los tratamientos realizados desde sus ítems y el historial de planes.

### Modified Capabilities
- `treatments`: un tratamiento puede registrarse **enlazado a un ítem** de un plan aceptado del mismo paciente
  (requirement nuevo); el resto del registro no cambia.

## Non-goals

- **Adendas** (ítems nuevos sobre un plan aceptado): `update-treatment-plans`, el change siguiente. Aquí solo existe el
  bloque original.
- **Varios planes vivos a la vez** (p. ej. ortodoncia en paralelo): uno solo; pasar a varios después es quitar el
  índice único y nombrar los planes.
- **Descuento global** sobre el total y la **vista del presupuesto para la recepción**: `patient-billing`.
- **Firma del paciente** al aceptar e **impresión/PDF** del presupuesto: la firma va con el consentimiento informado
  (⚠️ bloquea el primer paciente real, `ADR-0016`); el documento imprimible, en un change posterior.
- **Métricas** (conversión de presupuestos, monto aprobado por mes): `dashboard`, que leerá estado, fechas y montos que
  este change ya guarda.
- **Cantidades** por ítem: un ítem es un acto; tres obturaciones son tres ítems.

## Impact

- **Backend**: dominio nuevo `service.treatmentplan` (plan, bloques, ítems, ciclo). `service.treatment` gana la
  validación del ítem al registrar, así que la arista nueva es `treatment → treatmentplan`; el plan lee el estado de
  sus ítems desde el repositorio de tratamientos (persistencia), sin arista inversa; `TreatmentLocation` pasa a `common`
  para que la usen los dos dominios. Migración nueva con
  `treatment_plan`, `treatment_plan_block`, `treatment_plan_item` (RLS forzada, FK compuestas, índice único parcial del
  plan vivo, inmutabilidad de lo presentado por trigger) y la columna `treatment.plan_item_id`. Inventario de
  `TenantTableClassification` (`ADR-0022`) y mapa de límites (`ADR-0021`).
- **Contrato**: `contracts/openapi.json` y cliente orval regenerados.
- **Frontend**: módulo `treatment-plans` (plan vivo e historial, editor del presupuesto, presentar/aceptar/anular/
  abandonar/finalizar, "Realizar" por ítem que reusa el diálogo de registrar de `treatments`), acceso desde la ficha del
  paciente. Estándares en `docs/frontend.md`.
- **Docs**: `docs/domain.md` (modelo de `treatment-plans`) y `docs/vision.md` (estado).
