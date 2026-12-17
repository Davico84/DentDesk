# Tasks

## 1. Decisión y base de datos

- [x] 1.1 Al implementar, marcar `ADR-0023` como implementado y completar los requirement/test en su fila de `docs/compliance/regulatory-matrix.md`. Verifica: enlaces válidos
- [x] 1.2 `V36__patient_billing.sql` (design.md D1): `patient_payment` y `patient_payment_annulment` con `NOT NULL`, `CHECK`, `UNIQUE`, FK compuestas, índices, RLS forzada, triggers `55000` y `REVOKE`; declararlas en `TenantTableClassification.DECLARED` y los `REVOKE` en `AbstractRlsIntegrationTest` si hace falta. Verifica: `TenantTableInventoryIT` y `MigrationsAsNonSuperuserOwnerIT` en verde
- [x] 1.3 IT de base: aislamiento por clínica e `INSERT` ajeno rechazado, FK compuestas, monto ≤ 0, medio fuera de lista, referencia `''`, motivo en blanco, cada columna obligatoria en `NULL`, segunda anulación y `request_id` repetido rechazados; `UPDATE` y `DELETE` rechazados para el rol de la aplicación y para el dueño ("Pagos inmutables también en la base de datos")

## 2. Backend: cuenta y pagos

- [x] 2.1 Entidades, enum del medio y repositorios; consulta de cargos con las columnas de D2 en `TreatmentRepository`. Entrada `billing → patient` en `ServiceDomainBoundariesTest.ALLOWED`. Verifica: tests de arquitectura en verde
- [x] 2.2 Cuenta (saldo, cargos y pagos con `annullable`) y `GET /patients/{id}/account`. Un test por scenario de "Cuenta del paciente" (incluidos sin sesión → `401` y paciente de otra clínica → `404`) y de "Cargos sin datos clínicos": el último compara el conjunto exacto de campos del JSON, con un `MEMBER` sin capacidad y con un odontólogo
- [x] 2.3 Registrar un pago (D3) y su `POST`. Un test por scenario de "Registrar un pago a cuenta" (reloj fijo a las 21:00 de Lima, paciente dado de baja, paciente de otra clínica) y de "Un reintento no duplica el pago" (mismo identificador con otro paciente, dos pagos iguales a propósito), con las carreras en pool propio: mismo identificador a la vez en un paciente y en dos; dos pagos distintos a la vez dejan `balance_after` exactos
- [x] 2.4 Anular (D4) y su `POST`. Un test por scenario de "Anular un pago con motivo", con reloj fijo para el cambio de día y, en pool propio, dos carreras: dos anulaciones, y un pago contra una anulación (los dos quedan, `balance_after` corresponde al orden y el saldo final es exacto)
- [x] 2.5 `GET /cash-register` (D5). Un test por scenario de "Caja del día", incluidos `MEMBER` → `403`, fecha futura → `400`, pagos de otra clínica y la anulación de un pago de otro día vista desde ambas fechas
- [x] 2.6 Regenerar `contracts/openapi.json` (solo agrega; `operationId` únicos, errores RFC 9457). Verifica: `mvn verify` en verde

## 3. Frontend: cuenta del paciente

- [x] 3.1 Regenerar el cliente orval; módulo `patient-billing` en `ALLOWED` de `eslint.config.js`; hooks de React Query con la clave bajo `TREATMENT_KEYS.all`; schemas Zod en paridad con los DTO. Verifica: `eslint.boundaries.test.ts` y tests de los schemas en verde
- [x] 3.2 Ruta, screen de una línea y botón "Cuenta" en la ficha; saldo (debe, a favor, al día) y lista única de movimientos; carga, error, vacía y no encontrada. Tests de orden, anulados y los tres estados del saldo
- [x] 3.3 Diálogo "Registrar pago" con el saldo a la vista y `request_id` estable. Tests: monto y medio obligatorios, aviso de saldo a favor, reintento con el mismo `request_id`, `409` que refresca la cuenta
- [x] 3.4 Anular con motivo, ofrecido solo si `annullable`. Tests: oculto si no, motivo obligatorio, la cuenta se refresca

## 4. Frontend: constancia de pago

- [x] 4.1 Agregar `jspdf` con import dinámico; `receiptContent` y `renderReceiptPdf` (D6). Tests de "Constancia del pago en PDF" sobre el contenido (sin tratamientos, saldo fijado, ANULADO, tildes y ñ) y sobre el logo que falla o tarda. Verifica: `pnpm build` deja `jspdf` fuera del chunk inicial
- [x] 4.2 Diálogo de la constancia (D7), al registrar un pago y desde cada pago de la cuenta. Tests de "Entregar la constancia por WhatsApp": con y sin `canShare`, `AbortError`, teléfono con espacios, sin código de país, menor con responsable

## 5. Frontend: caja

- [x] 5.1 Sección `cash-register` en `sections.ts`, `navItems.ts` y rutas; selector de fecha hasta hoy (`clinicToday`), totales por medio, pagos y anulaciones de días anteriores. Tests de "Caja del día" en la interfaz, incluido que un `MEMBER` no la ve en el menú ni entra por URL

## 6. Cierre

- [x] 6.1 `docs/domain.md`: reemplazar el bosquejo `Invoice`/`InvoiceLine` (también en "Ficha dental") por la cuenta, el pago y su anulación. Verifica: no queda ninguna mención a `Invoice`
- [x] 6.2 `mvn verify`, `pnpm validate` y `openspec validate add-patient-billing --strict` en verde
- [x] 6.3 Prueba manual con datos falsos: como recepcionista sin capacidad clínica, ver la cuenta, cobrar, anular y entregar la constancia desde PC y celular; como `ADMIN`, anular un pago ajeno y revisar la caja. "Compartir" exige HTTPS: en el celular por LAN no aparece y se prueba en producción tras el release

## Workflow follow-up

- Revisión de Codex del proposal y la spec (prompt en el chat) y PR del propose a `dev`.
- Tras el release: en Neon, las consultas de roles de `docs/deployment.md` §4.2 y, para las dos tablas nuevas, `relrowsecurity`/`relforcerowsecurity`, triggers y permisos de `odontorisas_app`.
- Al archivar: sincronizar `patient-billing` (nueva) y `treatments` (modificada); `docs/vision.md` como construida.
