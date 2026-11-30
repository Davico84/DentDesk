## Why

Hoy Dentdesk registra al paciente, su historia, su odontograma, la cita y la nota de consulta, pero no **lo que el
odontólogo hizo** ni **cuánto cuesta**. Sin eso no hay presupuesto (`treatment-plans`) ni cobro (`patient-billing`).
Es el paso 3 del corte MVP para vender (`docs/vision.md` §2.1, fila 7): `treatments` es la **acción** sobre el
estado dental que guarda `dental-chart` (`docs/vision.md` §2), y su gate (la Historia Clínica sellada) ya está
expuesto desde `add-clinical-history` (`ADR-0011`).

## What Changes

- Nueva capacidad **`treatments`** (fila 7 de `docs/vision.md`): el registro de los **procedimientos realizados** a
  un paciente, con su costo. **Solo lo realizado**: lo planificado es una intención y pertenece a
  `treatment-plans` (`ADR-0012`: *"PLANNED es una intención, no un estado"*).
- **Tarifario de la clínica**: catálogo de procedimientos con nombre, **código opcional** y precio en soles. Lo
  administra solo el `ADMIN`: alta, edición (el nuevo precio rige a futuro) y desactivación sin borrar.
- **Registrar un tratamiento realizado**: paciente activo con **Historia Clínica sellada** (`enabledForTreatment`),
  un procedimiento activo del tarifario, la **fecha de realización** (no futura, en la zona de la clínica) y una
  observación opcional. El nombre, el código y el precio del procedimiento se **copian** al registrar; el precio
  copiado se puede ajustar en ese momento (p. ej. un descuento) y después no cambia aunque el tarifario cambie.
- **Ubicación en la boca**: `GENERAL` (p. ej. profilaxis), `PIEZA` con superficies opcionales (p. ej. obturación
  MO de la 16) o `RANGO` de piezas (p. ej. puente 14–16). Reutiliza las reglas FDI y de superficies del
  odontograma.
- **Firma**: registrar y anular exigen **capacidad clínica efectiva** en la clínica activa, y el tratamiento guarda la
  **credencial fotografiada** del firmante, igual que la admisión y la nota (`ADR-0016`, `ADR-0018` D6).
- **Enlace opcional con la nota de consulta** del mismo paciente (abierta o sellada): la nota no se modifica; el
  enlace vive en el tratamiento, y desde la nota se ven los tratamientos registrados en esa atención.
- **No se edita: se anula** con motivo obligatorio, solo por quien lo registró. La anulación es un **asiento
  propio** que no modifica el tratamiento, que sigue visible y distinguible; la corrección es anular y registrar
  de nuevo. Tratamientos y anulaciones son de **solo inserción también en la base**: permisos revocados y trigger,
  como el odontograma y la nota (`ADR-0014` D4).
- **Listado** de los tratamientos del paciente **solo con capacidad clínica**: un tratamiento es dato clínico
  (`ADR-0016` D2) y a quien no la tiene se le **deniega** con el motivo, sin lista parcial (D3). Es la primera
  capacidad que nace con esa puerta de lectura; el tarifario, en cambio, es administrativo y lo ve todo el
  personal.
- API nueva bajo `/api/procedures` y `/api/patients/{patientId}/treatments`; errores en RFC 9457.

## Capabilities

### New Capabilities
- `treatments`: los procedimientos realizados a un paciente y su costo: el tarifario de la clínica, el registro
  firmado de lo realizado con su ubicación en la boca, el enlace opcional a la nota de consulta, la anulación con
  motivo y el listado por paciente.

### Modified Capabilities
- `clinical-history`: una nota abierta con tratamientos enlazados deja de estar vacía y no se descarta (surgió al
  implementar: la FK del tratamiento a la nota no admite borrarla, design.md D3). El gate lee `enabledForTreatment` y
  la capacidad clínica tal como ya existen.

## Non-goals

- **Planes de tratamiento y presupuesto**: `treatment-plans` (fila 8), change propio sobre lo que deje este.
- **Consentimiento informado**: fuera de este change. Construirlo como **prueba** (`ADR-0016`: quién firma, el
  tutor en menores, el documento) es casi un change entero. ⚠️ **Bloquea el primer paciente real**, no el MVP con
  datos ficticios; queda anotado en `docs/vision.md`.
- **Asiento automático en el odontograma** al realizar un tratamiento: necesita el odontograma de evolución (fase
  2, `ADR-0012`). Hoy el tratamiento solo **referencia** piezas y superficies; no escribe asientos.
- **`DentalNote`** del bosquejo de `docs/domain.md`: la nota de consulta (`ADR-0020`) ya es la nota clínica; una
  segunda duplicaría el libro de actas.
- **Cobro**: estado de pago, facturas y comprobantes son `patient-billing`.
- **Código oficial obligatorio** (p. ej. CPMS del MINSA): el código es opcional y libre; exigirlo pide el texto
  oficial de la norma, no un resumen.
- **Multimoneda**: un solo importe en soles (PEN) con dos decimales.
- **Anulación por el `ADMIN`** u otro miembro, y edición de un tratamiento registrado.
- **Puerta de lectura clínica en las demás capacidades** (historia, odontograma, notas): sigue siendo su change
  propio (`ADR-0016` D7); aquí solo nace en tratamientos. Tampoco entran el hash de integridad (`ADR-0014` D1), la
  auditoría de acceso ni el cifrado de columnas (`ADR-0016` D4/D5), que faltan para todo el dominio clínico.
- **Vista de tratamientos para la recepción** (procedimiento, fecha y precio para cobrar): la diseña
  `patient-billing` como recurso administrativo propio.
- **Importar un tarifario** o tarifarios por convenio o aseguradora.

## Impact

- **Backend**: paquete de dominio nuevo `service.treatment` con entidades, repositorios, servicios y controladores
  del tarifario y de los tratamientos. Reutiliza `ClinicalHistoryService.getEnablementStatus`,
  `ClinicalCapacityService.require()` (firma con `SignerSnapshot`), `FdiTooth`/`ToothSurface` de `common` y la
  nota de consulta para validar el enlace. Migración nueva con tres tablas de negocio (`treatment_procedure`,
  `treatment`, `treatment_annulment`) con RLS forzada por organización, FK compuestas (`docs/backend.md` §8.1) y,
  en las dos últimas, solo inserción (`REVOKE` + trigger); se suman al inventario de `TenantTableClassification`
  (`ADR-0022`).
- **Límites entre módulos** (`ADR-0021`): dominio nuevo `treatment` en el mapa de ArchUnit, que depende de
  `clinicalhistory`, `consultationnote`, `patient` y `staff`; módulo nuevo `treatments` en el mapa de ESLint.
  Sin arista hacia `dentalchart`: la dependencia de `ADR-0012` es de orden de construcción, no de código (design.md
  D6). Aristas nuevas justificadas en el PR.
- **Contrato**: `contracts/openapi.json` y cliente orval regenerados.
- **Frontend**: módulo `treatments` (lista del paciente, diálogo de registrar con ubicación, anular), sección de
  tratamientos en la ficha del paciente y en la nota de consulta, y pantalla de **tarifario** en ajustes para el
  `ADMIN`. Estándares en `docs/frontend.md`.
- **Docs**: `ADR-0016` y `ADR-0014` (notas de implementación) y su fila en `docs/compliance/regulatory-matrix.md`;
  `docs/domain.md` (el bosquejo de `Treatment`/`DentalNote`/`Consent` queda marcado como reemplazado
  por este change desde el propose; el modelo final entra al archivar), `docs/vision.md` (estado de `treatments` y
  el aviso del consentimiento).
