# Proposal: add-clinical-record-export

## Why

La NTS 139 (5.3.3 r) obliga a entregar **copia de la historia clínica** al paciente que la pide en **5 días**, y no
atender ese pedido es infracción grave (Regl. Ley 29733 art. 133 num. 1; ver `ADR-0019` D10). Hoy Dentdesk no puede
producirla: la información existe, repartida entre la historia inicial, el odontograma, las notas de consulta y los
tratamientos, pero no hay un documento que la reúna.

Es además la **primera capa del cierre de una clínica** (`ADR-0019` D2: devolver el expediente antes de suprimir): el
expediente completo de la clínica se armará después, paciente por paciente, sobre este mismo documento.

## What Changes

- **Copia de la historia clínica** de un paciente como **documento imprimible** en el navegador, fuera del shell de la
  app, con el patrón del presupuesto imprimible (`update-treatment-plans-printable-budget`): barra "Imprimir / Volver"
  que no sale en el papel, negro sobre blanco en claro y en oscuro.
- **Contenido**: filiación, antecedentes vigentes, historia clínica inicial sellada, odontograma sellado, notas de
  consulta selladas (con sus correcciones, diagnósticos, antecedentes y hallazgos atendidos) y tratamientos realizados
  (los anulados, marcados con su motivo). Solo lo **sellado o firmado**; lo anulado y lo corregido entran marcados.
- **Solo el ADMIN de la clínica** emite la copia (Regl. Ley 29733 art. 46 num. 4): la acción "Copia de la historia" en
  la ficha del paciente y la ruta del documento son de ese rol; el backend lo exige.
- **Registro de cada emisión** (Regl. art. 46 num. 3): tabla de solo inserción con clínica, paciente, quién (con su
  nombre al emitir) y cuándo, conservada al menos 2 años. Abrir la copia la registra primero; la fecha, la hora y el
  nombre impresos en el pie son los del registro. Sin registro no hay copia.

## Capabilities

### New Capabilities

- `clinical-record-export`: la entrega de la historia clínica fuera del sistema. Nace con la copia de un paciente y su
  registro de emisiones; el expediente completo de la clínica, con hash canónico, cifrado y checksum, la extenderá.

### Modified Capabilities

Ninguna. La acción nueva en la ficha no cambia las reglas de `patients`: se suma a Editar y Dar de baja/Reactivar y se
especifica en `clinical-record-export`.

## Non-goals

- **Hash canónico, firma y evidencia de integridad** (`ADR-0014` D1–D3): van en el change del expediente completo, que
  es el que los exige (`ADR-0019` D9).
- **Expediente completo de la clínica** y **cierre de la clínica**: changes posteriores.
- **PDF generado en el servidor**: la copia la imprime o guarda como PDF el navegador.
- **Quién pidió la copia y la fecha del pedido** (control del plazo de 5 días) y **pantalla para consultar el
  registro**: fuera.
- **Procedimiento de disposición del registro**: este change garantiza la conservación mínima de 2 años (no se borra
  antes, tampoco el dueño) y **solo habilita** el borrado posterior que pide el D.S. 016-2024-JUS art. 46 num. 3. Quién
  lo autoriza, cómo se ejecuta y cómo queda registrada cada disposición llegan con la política del registro de accesos
  completo (contrato mínimo en design.md D3).
- **Plan de tratamiento, cuenta y pagos**: no son historia clínica; el plan tiene su propio presupuesto imprimible.
- **Borradores**: la historia inicial en borrador y las notas abiertas no entran.
- **Copia emitida por un profesional que no es ADMIN**: decisión del explore (solo el ADMIN).

## Impact

- **Backend**: migración nueva `clinical_record_copies` (solo inserción, FK compuesta al paciente, RLS forzada
  por clínica, triggers que rechazan `UPDATE` y `TRUNCATE`, y el `DELETE` de emisiones de menos de 2 años), clasificada en el inventario de `multi-tenancy`; `POST
  /patients/{patientId}/clinical-record-copies` solo para `ADMIN`; dominio nuevo declarado en
  `ServiceDomainBoundariesTest`; contrato OpenAPI regenerado.
- **Frontend**: módulo `clinical-record-export` (documento, secciones, hook del registro), ruta de documento fuera de
  `AppLayout` solo para `ADMIN`, acción en la tarjeta de identidad de la ficha. Reusa el odontograma en modo no
  interactivo y lo que ya muestran la historia, las notas y los tratamientos. Diseño: `frontend-design` antes de
  codear y auditoría `impeccable` antes del PR (`docs/frontend.md` §4).
- **Docs**: `docs/compliance/regulatory-matrix.md` (NTS 139 5.3.3 r, Regl. art. 46.3/46.4), `docs/domain.md`,
  `docs/vision.md`.
