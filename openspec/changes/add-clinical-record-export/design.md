# Design: add-clinical-record-export

## Context

Motivación y alcance en `proposal.md`. Lo que condiciona el enfoque:

- **Los datos ya llegan al front**, por endpoints existentes y con sus firmantes (`SignerResponse`: nombre, colegiatura,
  vigencia; `signedBeforeCredentials`):
  - `GET /patients/{id}` (filiación) · `GET /patients/{id}/clinical-background` (antecedentes vigentes)
  - `GET /patients/{id}/clinical-history` (historia inicial, `status` DRAFT/COMPLETED)
  - `GET /patients/{id}/dental-chart` (hoy **un** odontograma por paciente, tipo `INITIAL`, con `status` y hallazgos)
  - `GET /patients/{id}/consultation-notes` (notas completas, con diagnósticos, antecedentes, correcciones y hallazgos)
  - `GET /patients/{id}/treatments` (realizados y anulados, con motivo)
- **Patrón probado**: el presupuesto imprimible (`update-treatment-plans-printable-budget` D1, D4, D5): ruta de
  documento fuera de `AppLayout`, barra `print:hidden`, `window.print()` a mano, colores neutros fijos y la
  neutralización del tema oscuro en `@media print` (ya está en `globals.css`).
- **No hay registro de accesos** en el sistema. Este change crea el primer tramo: las emisiones de copias.

## Goals / Non-Goals

**Goals:**
- Que el ADMIN pueda entregar la copia en minutos, con lo que la norma pide y nada de lo que no es historia.
- Que cada copia deje constancia inalterable de quién la emitió y cuándo, y que esa constancia sea la que va impresa.

**Non-Goals:**
- Evidencia de integridad (hash, firma): el change del expediente completo.
- Generar el PDF en el servidor.

## Decisions

### D1. Ruta de documento propia, solo ADMIN, fuera de `AppLayout`

`/patients/:id/clinical-record` bajo `RequireAuth roles={["ADMIN"]}`, fuera de `AppLayout`, junto a la del
presupuesto. Se llega desde la acción **"Copia de la historia"** en la tarjeta de identidad de la ficha, visible solo
al ADMIN, con el mismo peso visual que Editar. Misma pestaña y `window.print()` a mano, por las razones de D1 del
presupuesto (sesión en memoria, bloqueadores de ventanas, no imprimir a medio cargar).

- La guarda del front es conveniencia: la autoridad es el `POST` de D2, que exige `ADMIN`. Un `MEMBER` que llegue a
  la ruta ve el acceso denegado del shell y no dispara el registro.
- *Alternativa descartada*: un diálogo en la ficha. Un documento de varias páginas no cabe en un diálogo y no se
  imprime limpio.

### D2. Registrar antes de mostrar: `POST /patients/{patientId}/clinical-record-copies`

Al montar, el documento llama al `POST`; el backend inserta la fila y devuelve `{ id, issuedAt, issuedByName,
treatments }` (los tratamientos, por D8). Solo
con esa respuesta se cargan y pintan las secciones, y el pie usa `issuedAt` e `issuedByName`. Si falla el registro
(red, 5xx), un estado de error con **Reintentar**; el documento no aparece.

- **Si la emisión se registró pero falla la carga de una sección**, el documento tampoco se muestra (nunca una copia
  incompleta): la página dice que no se pudo cargar y **Reintentar** vuelve a empezar, con una emisión nueva. La
  emisión anterior queda registrada: hubo un acceso, aunque no llegó a papel.

- **Cada apertura es una emisión** (spec): volver y abrir de nuevo registra otra. Es lo honesto: cada papel tiene su
  constancia. La mutación se dispara una vez por montaje (guardada con una referencia, por el doble montaje de
  `StrictMode` en desarrollo).
- `404` si el paciente no existe o es de otra clínica (RLS + búsqueda por id, como el resto de `/patients/{id}`).
  Un paciente **dado de baja** sí se emite: la historia se conserva 20 años aunque ya no se atienda.
- *Alternativa descartada*: registrar al imprimir (`beforeprint`). El navegador no avisa si el usuario canceló el
  diálogo ni si guardó como PDF; y quien ve el documento en pantalla ya accedió a la copia (art. 46.3 habla de
  visualización y exportación).

### D3. Tabla `clinical_record_copies`: solo inserción, RLS forzada

```
clinical_record_copies
  id               BIGSERIAL PK
  organization_id  BIGINT NOT NULL  -> organizations   (RLS)
  patient_id       BIGINT NOT NULL  -- FK compuesta (organization_id, patient_id) -> patients (organization_id, id)
  issued_by        BIGINT NOT NULL  -> users
  issued_by_name   VARCHAR(120) NOT NULL   -- nombre al emitir: la constancia no cambia si el usuario se renombra
  issued_at        TIMESTAMPTZ NOT NULL DEFAULT now()
```

- **FK compuesta** `(organization_id, patient_id)`, como `treatments` (V34): una fila no puede unir una clínica con un
  paciente de otra.
- RLS forzada con política por `organization_id` (como el resto del negocio) y clasificada en el inventario de
  `multi-tenancy`. El rol de la app tiene solo `SELECT` e `INSERT`, más `USAGE, SELECT` sobre la secuencia del `id`
  (como V37).
- **Retención (Regl. Ley 29733 art. 46 num. 3):** el registro se conserva **como mínimo 2 años** y después se dispone
  por un procedimiento documentado; "no borrable" sería más estricto que la norma y la contradice (`ADR-0019` D5).
  Por eso: trigger de **sentencia** que rechaza `UPDATE` y `TRUNCATE` a todos (errcode `55000`, el patrón de V37, que
  es el que bloquea `TRUNCATE`; V34 solo bloquea `UPDATE` y `DELETE`), y trigger de **fila** en `DELETE` que rechaza
  borrar una emisión de menos de 2 años, también al dueño. La app no tiene `DELETE`. Límite: una emisión **que cumplió** 2 años
  (`issued_at <= now() - interval '2 years'`) ya es borrable.
- **Este change solo habilita el borrado posterior a los 2 años**; no lo ejecuta ni define quién lo autoriza. El
  procedimiento de disposición llega con la política del registro de accesos completo, y su contrato mínimo queda
  fijado desde ya: lo ejecuta el operador de Dentdesk por un procedimiento documentado, nunca la app, y cada
  disposición deja constancia (qué rango se dispuso, quién, cuándo y con qué autorización). Fuente: D.S. 016-2024-JUS
  art. 46 num. 3, texto oficial en `docs/compliance/normas/`.
- `issued_by` e `issued_by_name` salen de la sesión y de la fila del usuario al emitir, nunca de la petición;
  `organization_id` lo pone el contexto de tenancy.
- Sin `ON DELETE CASCADE`: un paciente no se borra (solo se da de baja), y el registro no se pierde con él.

### D4. Dominio nuevo `service.clinicalrecord`

Servicio y controlador propios. Depende de `patient` (existencia del paciente en la clínica) y de la identidad de la
sesión (el nombre para `issued_by_name` sale del `UserRepository`). Aristas nuevas `clinicalrecord → patient` y
`clinicalrecord → treatment` (D8) declaradas en `ServiceDomainBoundariesTest`, y **ninguna** hacia `clinicalhistory`,
`dentalchart` o `consultationnote`: el documento lee la historia, el odontograma y las notas por sus endpoints, que no
exigen capacidad clínica.

### D5. Frontend: módulo `clinical-record-export`, secciones por archivo

```
modules/clinical-record-export/
  components/ClinicalRecordCopy.tsx          feature: registra (D2), carga todo, estados
  components/ClinicalRecordHeader.tsx        clínica, paciente, título
  components/Section*.tsx                    una por sección (filiación, antecedentes, historia,
                                             odontograma, notas, tratamientos), cada una con su vacío
  components/CopyFooter.tsx                  pie repetido por página
  hooks/useClinicalRecordCopy.ts             mutación del registro + queries de lectura
  utils/recordDisplay.ts                     filtros "solo sellado", orden, etiquetas
```

- Las queries reusan las claves de las pantallas de cada módulo (vienen de caché si se llega desde ahí). Los
  formateos existentes (`locationLabel` de `treatments`, etiquetas de diagnóstico, fechas) se reusan; en el mapa
  `ALLOWED` de `eslint.config.js` y en `docs/frontend.md` §1.1 se declaran **solo las aristas que el módulo importe de
  verdad** (previstas: `patients`, `clinical-history`, `dental-chart`, `treatments`); ninguna "por si acaso".
- **Odontograma**: `Odontogram` de `dental-chart` con `interactive={false}`, más la lista de hallazgos en texto
  (el dibujo solo no basta en blanco y negro). Se verifica en la prueba manual que se imprime bien.
- **Solo lo sellado** (spec), por tipo: historia `COMPLETED`, odontograma `SEALED`, notas `SELLADA`. Los
  tratamientos no tienen sellado (nacen firmados): entran `REGISTRADO` y `ANULADO`, este último marcado. Filtros en
  `recordDisplay.ts` con test unitario. Notas de la más antigua a la más reciente por `attendedAt`. El precio del
  tratamiento no se imprime (spec: sin montos).
- **Correcciones**: bajo el campo que corrigen (`CorrectionResponse.field`), con motivo y fecha, sin tocar el texto
  original.
- **Colores**: negro, blanco y grises neutros fijos, como el presupuesto (su D5): el papel no se tematiza.

### D8. Tratamientos para un ADMIN sin capacidad clínica: vienen con la emisión

`GET /patients/{id}/treatments` exige capacidad clínica vigente (`TreatmentService.requireClinicalReader`), y un ADMIN
dueño o administrativo no la tiene. Decisión del user: la respuesta del `POST` de D2 **incluye los tratamientos del
paciente**, realizados y anulados con su motivo, **sin precio**. La excepción a la regla de capacidad clínica queda
acotada a una copia **registrada**: no existe otra forma de leer tratamientos sin colegiatura, y responde a la
obligación legal de la clínica (NTS 139 5.3.3 r). El endpoint clínico general no cambia.

- El servicio de `clinicalrecord` pide a `treatment` una lectura de exportación sin la comprobación de capacidad (un
  método propio, no `list()`). **Una sola transacción y una sola conexión** para la inserción y la lectura: el método
  de `treatment` se une a la transacción del llamador (`@Transactional` por defecto, **nunca** `REQUIRES_NEW` ni
  asíncrono), y el contexto de tenancy (`app.organization_id`, `SET LOCAL`) queda fijado antes de las dos. Si la lectura
  falla, la transacción se revierte y no queda emisión (test de rollback).
- Respuesta: `{ id, issuedAt, issuedByName, treatments: [...] }`; cada tratamiento con procedimiento, fecha, ubicación,
  firmante (nombre y colegiatura al firmar) y, si se anuló, motivo y fecha. Sin `price`.
- *Alternativas descartadas por el user*: un `GET` exclusivo de la copia (otra puerta de lectura sin colegiatura, no
  registrada) y exigir capacidad clínica para emitir (un dueño no odontólogo no podría cumplir los 5 días).

### D6. Pie por página

Pie con `position: fixed` en `@media print`, que Chrome y Edge repiten en cada hoja: "Copia de la historia clínica ·
emitida el <fecha y hora> por <nombre> · <clínica>". La numeración "página X de Y" no entra: CSS no la da de forma
fiable en los navegadores (los contadores de página de `@page` no están soportados de forma pareja).

### D7. Diseño visual

Regla del proyecto (`docs/frontend.md` §4): `frontend-design` antes de codear el documento, con la dirección aprobada
por el user, y auditoría `impeccable` antes del PR. El documento se pensó para A4; en pantalla se ve como la hoja.

## Risks / Trade-offs

- [Sin evidencia de integridad: la copia se puede alterar después de impresa] → aceptado en este change; el hash
  canónico llega con el expediente completo. El registro sí prueba que la clínica la emitió y cuándo.
- [El navegador agrega encabezado y pie propios] → la barra avisa que se desactiven en el diálogo, como el
  presupuesto.
- [Historias largas: muchas notas, documento de muchas páginas] → secciones con `break-inside: avoid` por nota; se
  prueba con datos de ejemplo extensos.
- [Reabrir registra otra emisión] → aceptado y explícito en la spec: cada papel, su constancia.
- [El odontograma no sale nítido en ciertas impresoras] → va acompañado de la lista de hallazgos en texto.

## Migration Plan

1. Migración nueva (siguiente versión libre) con la tabla, RLS, grants y triggers; sin datos que migrar.
2. Deploy normal. Rollback: revertir el front quita la acción; la tabla queda vacía o con registros, sin efecto.
3. Tras el deploy, en Neon: tabla con RLS forzada, grants `SELECT`/`INSERT` y triggers con `TRUNCATE`
   (misma verificación que `docs/deployment.md` §11.3).

## Open Questions

Ninguna que cambie specs o tareas.
