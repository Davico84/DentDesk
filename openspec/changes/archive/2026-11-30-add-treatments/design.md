## Context

Motivación y alcance: ver `proposal.md`. Lo que ya existe y este change reutiliza tal cual:

- **Gate de la Historia Clínica**: `ClinicalHistoryService.getEnablementStatus(patientId)` devuelve
  `{status, enabledForTreatment}`; `true` solo con `COMPLETED`, que es unidireccional (no vuelve a `DRAFT`).
- **Capacidad clínica**: `ClinicalCapacityService.require()` exige capacidad efectiva y devuelve un
  `SignerSnapshot` (usuario, nombre, COP, "habilitado hasta"), con bloqueo `FOR SHARE` de membresía y credencial;
  lo usan la admisión y la nota (`ADR-0016` D1/D7, `ADR-0018` D6). `current()` la evalúa sin bloquear, con su
  motivo cuando falta.
- **Ubicación dental**: `common.FdiTooth` (validez del número FDI, `applicableSurfaces`) y `common.ToothSurface`
  (M/D/V/P/L/O/I). Están en `common`, no en `service.dentalchart`.
- **Inmutabilidad en la base** (`ADR-0014` D4): ya construida para el odontograma y la nota con triggers de sellado
  (`V20`, `V22`, código `55000`), probada con SQL directo como rol de la aplicación. El servicio nunca emite esas
  sentencias, así que el `55000` no se traduce: es la última línea de defensa, no un camino de la API. La
  corrección de una nota sellada es una tabla aparte (`consultation_note_correction`): precedente de "asiento nuevo
  en vez de modificar".
- **Zona de la clínica**: `organization_settings.timezone`, que ya lee la nota para validar su fecha.
- **Roles**: `ADMIN` y `MEMBER`. La capacidad clínica es una credencial, no un rol (`ADR-0016` D7).
- **Límites** (`ADR-0021`): mapas `ALLOWED` en `ServiceDomainBoundariesTest` y en `eslint.config.js`.
- **Inventario RLS** (`ADR-0022`): toda tabla nueva con `organization_id` debe declararse en
  `TenantTableClassification.DECLARED` o el IT falla. Las políticas del proyecto usan solo `USING`, que PostgreSQL
  aplica también a las filas nuevas cuando no hay `WITH CHECK`.

## Goals / Non-Goals

**Goals:**
- Un tratamiento registrado y su anulación son **hechos de solo inserción**: ni el servicio ni la base admiten
  modificarlos o borrarlos.
- El precio y el nombre del tratamiento no dependen del tarifario después de registrar.
- Primera capacidad con la **puerta de lectura clínica** de `ADR-0016` D2/D3: sin capacidad clínica, se deniega.
- Aislamiento por clínica garantizado por la base (RLS forzada + FK compuestas), no solo por el código.

**Non-Goals:**
- Ningún cambio en las tablas o servicios de `dental-chart`, `clinical-history` ni `consultation-note`.
- Aplicar la puerta de lectura clínica a la historia, el odontograma o las notas: sigue siendo el change de la
  puerta de lectura (`ADR-0016` D7). Este change no la generaliza.
- **Hash de integridad** (`ADR-0014` D1): no está construido para ningún documento clínico (ni la historia ni las
  notas); se agrega para todos a la vez, no solo para tratamientos.
- Auditoría de acceso clínico (`ADR-0016` D4) y cifrado de columnas (D5): pendientes para todo el dominio clínico.
- Paginación del listado: un paciente tiene decenas de tratamientos, no miles.

## Decisions

### D1 — Tres tablas: tarifario, tratamiento y anulación

**`treatment_procedure`** (tarifario, editable): `id`, `organization_id`, `name` (`NOT NULL`, `btrim(name) <> ''`),
`code` (nullable: el servicio normaliza vacío o en blanco a `NULL`, y un `CHECK` impide guardar `''`),
`price numeric(10,2) NOT NULL CHECK (price >= 0)`, `active boolean NOT NULL`, timestamps `NOT NULL`. Índices
únicos `(organization_id, lower(name))` y `(organization_id, lower(code)) WHERE code IS NOT NULL`, y
`UNIQUE (organization_id, id)`.

**`treatment`** (solo inserción), todas las columnas `NOT NULL` salvo `procedure_code`, `observation` y
`consultation_note_id`:
- `id`, `organization_id`, `patient_id`, `procedure_id`; copia de `procedure_name`, `procedure_code`, `price
  numeric(10,2) CHECK (price >= 0)`.
- `performed_on date`; `location_kind` (`GENERAL`/`TOOTH`/`TOOTH_RANGE`); `teeth smallint[]` y `surfaces text[]`,
  con `DEFAULT '{}'`.
- `observation` (`CHECK length <= 1000`); `consultation_note_id`.
- Firma: `signed_by_user_id`, `signer_full_name`, `signer_cop_number`, `signer_licensed_until`, `registered_at`.

**`treatment_annulment`** (solo inserción): `id`, `organization_id`, `treatment_id` (`UNIQUE`: a lo sumo una por
tratamiento), `reason` (`btrim <> ''`, `length <= 500`), firma de quien anula (las mismas cuatro columnas),
`annulled_at`. El estado `ANULADO` del tratamiento **se deriva** de que exista su anulación: no hay columna
`status` que mantener sincronizada.

- **Nombres**: `procedure` es palabra clave de SQL; el prefijo evita comillas y deja claro el dueño.
- **FK compuestas** `(organization_id, patient_id)`, `(organization_id, procedure_id)`, `(organization_id,
  consultation_note_id)` y `(organization_id, treatment_id)`, sin `ON DELETE CASCADE` (`ADR-0014` D4): nada
  apunta a otra clínica (`docs/backend.md` §8.1). `patients` y `consultation_note` ya tienen su
  `UNIQUE (organization_id, id)` (V17, V21). Que la nota sea **del mismo paciente** lo valida el servicio (D3).
- **RLS forzada** con política `organization_isolation` (`USING`, que rige también al insertar) en las tres tablas;
  se agregan a la lista 1 de `TenantTableClassification`.
- **`CHECK` de la ubicación**, sin `NULL` que los esquive (columnas `NOT NULL`, y `array_position(x, NULL) IS NULL`
  para elementos nulos):
  - `GENERAL` ⇒ `teeth` y `surfaces` vacíos; `TOOTH` ⇒ una pieza; `TOOTH_RANGE` ⇒ dos o más piezas y sin superficies;
  - `teeth <@` la lista de los 52 números FDI válidos (permanentes 11–48, temporales 51–85);
  - `surfaces <@ '{M,D,V,P,L,O,I}'`;
  - sin repetidos en `teeth` ni en `surfaces`, con una función SQL `IMMUTABLE` de la migración (un `CHECK` no
    admite subconsultas).
- Lo que la base **no** puede saber —que una superficie aplique a esa pieza (`FdiTooth.applicableSurfaces`)— lo
  valida solo el servicio.
- **Alternativa descartada — tabla hija de piezas** (como `dental_chart_finding_tooth`): una tabla más con su RLS
  para a lo sumo una decena de números que nunca se consultan por separado; el arreglo se aísla con su fila.
- **Alternativa descartada — anulación en columnas de `treatment`** con un trigger que solo deje pasar
  `REGISTRADO → ANULADO`: obliga a admitir `UPDATE` sobre un registro clínico y a un trigger que distinga columnas.
  La tabla aparte deja las dos tablas en solo inserción, como la corrección de la nota.

### D2 — Inmutabilidad en el servicio y en la base (`ADR-0014` D4)

- **Servicio**: `Treatment` y `TreatmentAnnulment` sin *setters*; la API no expone `PUT`/`PATCH`/`DELETE` de
  tratamientos ni de anulaciones.
- **Permisos**: `REVOKE UPDATE, DELETE ON treatment, treatment_annulment FROM odontorisas_app` (después del grant
  por defecto de V6), y `REVOKE DELETE ON treatment_procedure` (el tarifario se desactiva, no se borra).
- **Trigger** `BEFORE UPDATE OR DELETE` en `treatment` y `treatment_annulment` que siempre rechaza con `55000`,
  como los de V20/V22: cubre un grant futuro por descuido o el dueño de la base, que salta los permisos pero no
  los triggers. Como en V20/V22, el servicio no emite `UPDATE`/`DELETE` sobre esas tablas, así que el `55000` no
  llega a la API y no se traduce.
- **Prueba**: SQL directo con el rol de la aplicación (`AbstractTenantAwareIntegrationTest`): `UPDATE` de precio,
  ubicación y firma, y `DELETE` de tratamiento y anulación, fallan y la fila no cambia.

### D3 — Orden de las comprobaciones al registrar y anular

**Registrar**, en una transacción: (1) `ClinicalCapacityService.require()` primero, como en las demás firmas
(orden de bloqueos); (2) paciente existe en la clínica (si no, `404`) y está `ACTIVE`; (3) `enabledForTreatment`;
(4) procedimiento existe en la clínica y está activo; (5) fecha no posterior a hoy en la zona de la clínica; (6)
ubicación; (7) nota, si viene: existe en la clínica y es del mismo paciente. La Historia Clínica no puede volver a
`DRAFT`, así que no hace falta bloquearla.

- La **fecha de realización** es una `LocalDate` (día clínico), no un instante; se guarda también `registered_at`.
- **Nota con tratamientos enlazados** (surgió al implementar): la FK `treatment → consultation_note` no tiene `ON
  DELETE` (un `SET NULL` sería un `UPDATE` sobre un registro de solo inserción), así que descartar una nota abierta
  que ya tiene tratamientos enlazados la rompería con un error de FK. `ConsultationNoteService.discard` los cuenta
  como contenido: la nota **no está vacía** y se rechaza con el mismo `409` de siempre. Lee el repositorio de
  `persistence`, como ya hace con las citas: no agrega una arista entre dominios de servicio.

**Anular**: (1) `require()`; (2) tratamiento existe en la clínica y es del paciente de la ruta; (3)
`signed_by_user_id` = usuario de sesión, si no `403`; (4) motivo; (5) insertar la anulación. Dos anulaciones
simultáneas: la `UNIQUE (treatment_id)` deja pasar una; la otra (`23505`) se traduce a `409` "ya anulado".

### D4 — Puerta de lectura clínica (`ADR-0016` D2/D3)

- **Clasificación**: el tarifario es **administrativo** (cualquier miembro lo consulta); los tratamientos, con su
  ubicación y su observación, son **clínicos**.
- Todo `GET` de tratamientos (del paciente, uno solo, de una nota) evalúa `ClinicalCapacityService.current()` antes
  de leer: sin capacidad efectiva, `403` con `errorType` y el motivo (`ClinicalCapacityRequiredException`, el mismo
  de la firma). **Deniega, no filtra**: nunca una lista vacía o recortada.
- La vista que necesitará la recepción para **cobrar** (procedimiento, fecha, precio) es un recurso administrativo
  distinto y lo diseña `patient-billing`; no se adelanta aquí.

### D5 — Precio: copia ajustable

El request trae `price` opcional. Ausente ⇒ se copia el del tarifario; presente ⇒ se valida (≥ 0, dos decimales)
y se guarda ese. En ambos casos se copian también nombre y código. El descuento como concepto es de
`treatment-plans`/`patient-billing`.

### D6 — Dominio `treatment` y sus aristas

Backend: paquete `service.treatment`. Entrada nueva en `ALLOWED`:
`"treatment" → clinicalhistory, consultationnote, patient, staff` — el gate, el enlace a la nota, el paciente y la
capacidad clínica. Ningún dominio existente depende de `treatment`: sin ciclo.

**Sin arista `treatment → dentalchart`**, aunque `ADR-0012` y `docs/vision.md` digan que `treatments` *depende de*
`dental-chart`: esa dependencia es de **orden de construcción y de modelo** (el estado existe antes que la acción
que lo cambia), no de código. Hoy `treatment` no usa nada de `service.dentalchart` —la notación FDI y las
superficies están en `common`— y `ADR-0021` pide que el mapa sea el grafo **real**: declarar una arista sin uso lo
afloja. La arista entra con el asiento automático en el odontograma de evolución (fase 2), que es cuando el código
la necesita.

Frontend: módulo `treatments` con `ALLOWED: ["patients", "staff"]` (datos del paciente y la capacidad clínica del
usuario). Para mostrar en la nota de consulta los tratamientos de esa atención, `clinical-history` gana la arista
`→ treatments`. Para no crear el ciclo `treatments → clinical-history`, el listado del backend devuelve también
`enabledForTreatment`, así `treatments` no necesita el hook de `clinical-history`.

### D7 — API

- `GET /api/procedures?activeOnly=&q=` (cualquier miembro) · `POST /api/procedures` · `PUT /api/procedures/{id}`
  (nombre, código, precio) · `POST /api/procedures/{id}/deactivate` · `POST /api/procedures/{id}/reactivate`
  (escrituras con `@PreAuthorize("hasRole('ADMIN')")`).
- `GET /api/patients/{patientId}/treatments?consultationNoteId=` → `{ items, totalRegistered,
  enabledForTreatment }`; cada ítem trae `status` (`REGISTRADO`/`ANULADO`, derivado) y, si está anulado, la
  anulación; `totalRegistered` suma solo los `REGISTRADO`.
- `GET /api/patients/{patientId}/treatments/{id}` · `POST /api/patients/{patientId}/treatments` ·
  `POST /api/patients/{patientId}/treatments/{id}/annulment` (`{ reason }`).
- Errores RFC 9457 con `errorType` propio por regla: Historia no sellada, paciente inactivo, procedimiento
  inactivo, nombre o código repetido y ya anulado → `409`; ubicación, fecha, precio, motivo o nota inválidos →
  `400`; no es el autor → `403`; sin capacidad clínica → `403` reutilizando el de `staff`; recurso de otra clínica
  → `404`.

### D8 — Frontend

- Pantalla **Tratamientos** del paciente (`/patients/:id/treatments`), accesible desde la ficha como la historia,
  el odontograma y las notas. Sin capacidad clínica: estado de acceso denegado con el motivo y el acceso a declarar
  la credencial (el `403` del backend manda; el estado local solo evita la llamada). Con capacidad: lista con
  estado, precio, ubicación legible ("16 · M O", "14–15–16", "General"), firmante y total; botón **Registrar**
  deshabilitado con el motivo si falta la Historia sellada o el tarifario no tiene procedimientos activos.
- **Diálogo de registrar**: procedimiento (combobox del tarifario activo, precarga el precio), fecha (hoy por
  defecto), ubicación (selector `GENERAL`/`PIEZA`/`RANGO` con piezas y superficies aplicables), importe y
  observación. Validación en el schema Zod con paridad del DTO (`docs/coding-style.md` §7).
- **Anular**: diálogo con motivo obligatorio; solo visible para el autor.
- **Nota de consulta**: sección "Tratamientos de esta atención" (lista filtrada por la nota y "Registrar" que
  precarga el enlace), visible solo con capacidad clínica.
- **Ajustes → Tarifario** (solo `ADMIN`, nueva sección en `core/config/sections`): tabla con búsqueda, alta,
  edición y desactivar/reactivar.
- Moneda: `Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" })`.

## Risks / Trade-offs

- **Consentimiento ausente** → un tratamiento real sin consentimiento firmado. Mitigación: Render Hobby ya prohíbe
  datos de salud reales; el aviso queda en `docs/vision.md` como bloqueante del primer paciente real.
- **Puerta de lectura solo en tratamientos** → hasta el change de la puerta de lectura, un `MEMBER` sin credencial
  lee la historia y las notas pero no los tratamientos. Es inconsistente, pero en la dirección correcta: el dato
  nuevo nace cumpliendo `ADR-0016` en vez de sumarse a la deuda.
- **La recepción no ve tratamientos** hasta `patient-billing`. Aceptado: en el MVP quien registra es el odontólogo,
  y el cobro llega con su propia vista administrativa (D4).
- **Anulación solo por el autor** → si el odontólogo deja la clínica, nadie puede anular sus registros. Aceptado
  para el MVP (consistente con la corrección de notas); se revisa con `patient-billing`.
- **Arreglos en la fila** (D1) → "todos los tratamientos de la pieza 16" necesita `= ANY(teeth)` sin índice.
  Aceptado: ninguna pantalla lo pide hoy; un índice GIN se agrega si aparece.
- **Precio ajustable sin motivo** → la observación opcional sirve; un descuento formal es de `treatment-plans`.
- **Tarifario vacío** → una clínica nueva no registra nada hasta cargarlo. El botón deshabilitado lo dice y lleva a
  Ajustes → Tarifario. No se siembran procedimientos: nombres y precios son de cada clínica.

## Migration Plan

- Migración `V34__treatments.sql`: las tres tablas, índices, `CHECK`, la función de "sin repetidos", FK compuestas,
  RLS forzada, grants al rol de la aplicación con los `REVOKE` de D2 y los triggers de inmutabilidad. Sin datos que
  migrar.
- En Neon la migración corre con el dueño no superusuario y la RLS forzada aplica a Flyway: la migración solo crea
  objetos, no lee ni escribe filas de negocio.
- Rollback: tablas nuevas sin dependientes; el release no se revierte en caliente.
