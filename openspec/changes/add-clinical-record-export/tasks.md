# Tasks: add-clinical-record-export

## 1. Backend: registro de emisiones

- [ ] 1.1 Migración nueva (siguiente versión libre): `clinical_record_copies` (D3) con FK compuesta `(organization_id, patient_id)`, `issued_by_name`, RLS forzada por `organization_id`, grants `SELECT`/`INSERT` y `USAGE, SELECT` de la secuencia al rol de la app, trigger de sentencia que rechaza `UPDATE` y `TRUNCATE` (errcode `55000`) y trigger de fila que rechaza el `DELETE` de emisiones de menos de 2 años; clasificada en el inventario de `multi-tenancy`. Verifica: IT de base con los cuatro scenarios de "El registro de emisiones no se altera" (dueño, app, otra clínica, borrado de una emisión reciente, de una justo en el límite de 2 años y de una de más de 2 años por el dueño) e IT del inventario en verde
- [ ] 1.2 Entidad y repositorio; `ClinicalRecordCopyService` en el dominio nuevo `service.clinicalrecord` (D4): comprueba que el paciente exista en la clínica (también dado de baja), toma `issued_by` de la sesión y `issued_by_name` de la fila del usuario, inserta y, en la misma transacción, lee los tratamientos del paciente por un método de exportación de `treatment` sin la comprobación de capacidad y sin precio (D8). Aristas `clinicalrecord → patient, treatment` declaradas en `ServiceDomainBoundariesTest`. Verifica: test unitario del servicio y `ServiceDomainBoundariesTest` en verde
- [ ] 1.3 `POST /patients/{patientId}/clinical-record-copies` con `@PreAuthorize("hasRole('ADMIN')")`, respuesta `{ id, issuedAt, issuedByName, treatments }` sin precios, anotaciones OpenAPI (201/403/404). Verifica: IT HTTP de "Emisión registrada", "El emisor cambia de nombre", "Cada apertura es una emisión", "Servidor rechaza a un miembro", "Paciente de otra clínica", "Paciente dado de baja", "Administrador sin capacidad clínica" (y que `GET /treatments` le sigue respondiendo 403) y "Falla la lectura de tratamientos al registrar" (rollback: no queda fila en `clinical_record_copies`)
- [ ] 1.4 Contrato: `contracts/openapi.json` regenerado; `mvn verify` en UTC. Verifica: `ContractDriftIT` y la suite completa en verde

## 2. Frontend: base del documento

- [ ] 2.1 Regenerar el cliente orval. Verifica: `pnpm typecheck` en verde y el diff solo toca `generated/`
- [ ] 2.2 Dirección visual con `frontend-design` para el documento (encabezado, secciones, odontograma, notas con correcciones, tratamientos anulados, pie) y la acción en la ficha, anclada en `docs/frontend.md` §4 y el presupuesto imprimible. Verifica: el user aprueba la dirección antes de codear (D7)
- [ ] 2.3 Ruta `/patients/:id/clinical-record` solo `ADMIN`, fuera de `AppLayout` (D1); acción "Copia de la historia" en la tarjeta de identidad, solo para `ADMIN`. Verifica: Vitest de "Abrir la copia", "Volver", "Miembro sin la acción" y "Miembro que abre la dirección de la copia"
- [ ] 2.4 Módulo `clinical-record-export`: `ClinicalRecordCopy` registra una vez por montaje y solo entonces muestra el documento; error con Reintentar (D2); aristas nuevas en `ALLOWED` y `docs/frontend.md` §1.1. Verifica: Vitest/MSW de "Emisión registrada" (pie con la hora y el nombre del registro), "Cada apertura es una emisión", "Falla el registro", "Falla la lectura de tratamientos al registrar" y "Falla la carga de una sección después de registrar"

## 3. Frontend: contenido

- [ ] 3.1 `recordDisplay.ts`: solo lo sellado, orden de notas por `attendedAt`, etiquetas. Verifica: test unitario de "Historia en borrador o inexistente", "Nota abierta", tratamientos `REGISTRADO`/`ANULADO` y del orden
- [ ] 3.2 Secciones filiación (siempre presente), antecedentes (con su vacío) e historia inicial sellada (con su vacío si está en borrador o no existe), y firmas con colegiatura o "firmado antes del registro de credenciales" (D5). Verifica: Vitest/MSW de "Paciente con todo registrado", "Sección sin registros", "Historia en borrador o inexistente", "Documento firmado con colegiatura" y "Firmado antes del registro de credenciales"
- [ ] 3.3 Sección odontograma: `Odontogram` no interactivo más la lista de hallazgos en texto. Verifica: Vitest de que se muestra el odontograma sellado y de "Odontograma sin sellar"
- [ ] 3.4 Sección notas selladas con diagnósticos, antecedentes, hallazgos atendidos y correcciones bajo el campo corregido. Verifica: Vitest/MSW de "Nota abierta" y "Nota con una corrección"
- [ ] 3.5 Sección tratamientos desde la respuesta de la emisión (D8), no desde `GET /treatments`, con los anulados marcados y su motivo; sin plan, montos ni pagos. Verifica: Vitest/MSW de "Tratamiento anulado" y "Sin plan ni pagos"
- [ ] 3.6 Impresión: barra `print:hidden`, `window.print()` a mano, negro sobre blanco, pie por página (D6), `break-inside: avoid` por nota. Verifica: Vitest de "Imprimir" (se llama `window.print`) y un e2e Playwright que genera el PDF de una copia larga con `page.pdf()` en modo oscuro y comprueba que tiene varias páginas y que el pie y el texto negro están; la lectura visual del pie en cada hoja queda como aceptación manual declarada ("Modo oscuro", "Pie de cada página")
- [ ] 3.7 e2e Playwright: el ADMIN abre la copia desde la ficha y la ve completa; un `MEMBER` no ve la acción. Verifica: e2e en verde
- [ ] 3.8 Auditoría `impeccable` del documento y de la acción en la ficha, a 375 y 1280 px, en claro y oscuro, más la vista de impresión; aplicar solo los hallazgos que apruebe el user. Verifica: informe y re-captura

## 4. Docs y verificación

- [ ] 4.1 `docs/compliance/regulatory-matrix.md`: N5 (NTS 139 5.3.3 r) y la fila del art. 46 num. 3 y 4 con su avance, citando el texto oficial versionado en `docs/compliance/normas/` (NTS 139, D.S. 016-2024-JUS); la matriz es solo el índice. A8 anota que la copia existe y que el hash sigue pendiente. Verifica: las filas citan este change y el artículo oficial
- [ ] 4.2 `docs/domain.md`: la copia de la historia y su registro de emisiones. Verifica: el glosario o las entidades lo mencionan
- [ ] 4.3 Gates: `mvn verify` en UTC, `pnpm validate`, e2e y `openspec validate add-clinical-record-export --strict`. Verifica: todo en verde antes del PR
- [ ] 4.4 Prueba manual en local en la rama del change: copia de un paciente completo y de uno sin notas, impresión en claro y oscuro, reabrir registra otra emisión, un `MEMBER` no la ve. Verifica: el user confirma la prueba

## Workflow follow-up

- Al archivar: marcar `clinical-record-export` como construida en `docs/vision.md` y enlazar su spec.
- Tras el release, en Neon: tabla con RLS forzada, grants `SELECT`/`INSERT` y triggers con `TRUNCATE`.
- Siguientes: expediente completo de la clínica (hash canónico, cifrado, checksum) y cierre de la clínica.
