# Design

## Context

Motivación y alcance: ver `proposal.md`. Lo construido que condiciona el diseño:

- **`treatments`** (V34): el tratamiento guarda copia de nombre, código y precio, y el nombre del firmante; es de solo
  inserción y la anulación es un asiento aparte. Leerlo exige capacidad clínica: `TreatmentService.list` responde `403`.
- **Patrón de solo inserción** (V34): sin `UPDATE`/`DELETE` para `odontorisas_app` más trigger `55000` para el dueño.
- **Zona de la clínica**: `OrganizationSettings.timezone` (`America/Lima` por defecto; hoy nadie puede cambiarla).
- **Límites** (`ADR-0021`): `ServiceDomainBoundariesTest.ALLOWED` y `ALLOWED` de `eslint.config.js`. `ADR-0022`: toda
  tabla nueva se clasifica en el inventario RLS.
- **Documento imprimible** (`update-treatment-plans-printable-budget`): datos por React Query y logo con respaldo al
  nombre. La constancia no usa esa vía (D6): `window.print()` no da un archivo que adjuntar.
- El backend en producción duerme y despierta lento: los reintentos de un `POST` son un caso real.

## Goals / Non-Goals

**Goals:**
- El saldo nunca contradice a los tratamientos: se deriva, no se guarda ni se sincroniza.
- Ningún dato clínico sale del servidor hacia quien cobra.
- El dinero deja rastro: nada se edita ni se borra, tampoco en la base, y un reintento no cobra dos veces.

**Non-Goals:**
- Un modelo de factura (`Invoice`/`InvoiceLine`, el bosquejo de `docs/domain.md`): tiene forma de comprobante SUNAT,
  que está fuera. Se descarta.
- Dejar listo el terreno para imputar pagos o para SUNAT: se agregarían como asientos nuevos sin migrar los pagos.

## Decisions

### D1. Dos tablas; los cargos no se guardan

`V36__patient_billing.sql`:

| Tabla | Columnas propias |
|---|---|
| `patient_payment` | `patient_id BIGINT`, `amount NUMERIC(10,2) CHECK (amount > 0)`, `method VARCHAR(20) CHECK (method IN ('CASH','YAPE','PLIN','TRANSFER','CARD'))`, `reference VARCHAR(60) NULL CHECK (reference IS NULL OR btrim(reference) <> '')`, `paid_on DATE`, `registered_at TIMESTAMPTZ`, `registered_by_user_id BIGINT` → `users`, `registered_by_name VARCHAR(120) CHECK (btrim(registered_by_name) <> '')`, `balance_after NUMERIC(12,2)` (admite negativo: saldo a favor), `request_id UUID` |
| `patient_payment_annulment` | `payment_id BIGINT`, `reason VARCHAR(500) CHECK (btrim(reason) <> '')`, `annulled_on DATE`, `annulled_at TIMESTAMPTZ`, `annulled_by_user_id BIGINT` → `users`, `annulled_by_name VARCHAR(120) CHECK (btrim(annulled_by_name) <> '')` |

**Todas las columnas son `NOT NULL` salvo `reference`**, incluidas `organization_id` y las de autoría. El servicio
recorta la referencia y convierte la vacía o en blanco en `NULL`; la base no admite `''`.

Las dos con `organization_id`, autoría (`docs/backend.md` §8.6), FK compuestas por clínica sin `ON DELETE CASCADE`, RLS
forzada, `REVOKE UPDATE, DELETE` y trigger propio de solo inserción. `UNIQUE (organization_id, id)` en el pago, `UNIQUE
(organization_id, payment_id)` en la anulación y `UNIQUE (organization_id, request_id)`. Índices por
`(patient_id, paid_on)`, `(organization_id, paid_on)` y `(organization_id, annulled_on)`.

- `paid_on` y `annulled_on` guardan el **día de la clínica**, calculado por el servidor: la regla del mismo día y la
  caja comparan fechas, sin aritmética de zonas.
- El nombre de quien registra o anula se fotografía, como la firma de un tratamiento.
- **Descartado: guardar un cargo por tratamiento.** Duplica el dato y obliga a sincronizar cada anulación.

### D2. Los cargos se leen con una proyección mínima del tratamiento

`service.billing` no llama a `TreatmentService` (exige capacidad clínica). `TreatmentRepository` gana una consulta que
selecciona **solo** las columnas permitidas (fecha, nombre, código, precio, nombre del firmante, si existe anulación): lo
clínico ni siquiera llega a memoria, así que no hay un filtrado que olvidar. `@TenantId` y la RLS siguen valiendo.

No contradice `ADR-0016` D3 (denegar, no filtrar): el recurso clínico se sigue denegando entero; esto es **otro
recurso**, administrativo, con contrato propio. Pero es una excepción durable al D2 (el nombre del procedimiento revela
algo clínico) y vale para cualquier cobro futuro: queda decidida en
[`ADR-0023`](../../../docs/adr/0023-proyeccion-administrativa-del-tratamiento.md), con sus alternativas. La ficha ya habilita a todo el personal a ver pacientes; la cuenta sigue esa
regla.

- **Descartado: relajar la lectura de tratamientos.** Daría a recepción pieza, notas y motivos.
- **Descartado: código sin nombre.** El código es opcional en el tarifario y la caja no podría explicar el cobro.

### D3. Registrar: bloqueo por paciente, saldo fijado e idempotencia

En una transacción:
1. Bloquea la fila del paciente (`PESSIMISTIC_WRITE`); si no existe en la clínica, `404`. No mira si está dado de baja.
2. Busca `request_id`: si existe con los mismos datos, devuelve ese pago con `200`; con otros, `409`
   `/errors/payment-request-reused`.
3. Calcula el saldo y guarda el pago con `balance_after`; responde `201`.

El bloqueo serializa los pagos y anulaciones **del mismo paciente**: dos envíos simultáneos ven el pago del otro y el
saldo de la constancia es exacto. El `UNIQUE` cubre el mismo identificador en dos pacientes a la vez (`23505` → `409`).
Registrar un tratamiento no toma el bloqueo: el saldo de la constancia es el de lo confirmado hasta ese momento.

El front genera el `request_id` al abrir el diálogo y lo conserva mientras siga abierto. Ante un `409` refresca la cuenta
y pide revisar si el pago ya figura.

- **Descartado: calcular el saldo de la constancia al emitirla.** Cambiaría con cada tratamiento o anulación posterior.
- **Descartado: solo deshabilitar el botón.** No cubre la respuesta que se pierde con el servidor despertando.

### D4. Quién anula

En una transacción, el servicio **bloquea primero la fila del paciente**, con el mismo `PESSIMISTIC_WRITE` de D3, y
recién entonces lee el pago. Es el único bloqueo de las dos operaciones, así que no hay orden que pueda cruzarse. Un
pago y una anulación simultáneos quedan en serie: si la anulación va primero, el `balance_after` del pago ya la
descuenta; si va después, no. Los dos son correctos para el momento del pago, y el saldo de la cuenta coincide siempre.

Decide quién puede: `ADMIN` siempre; si no, solo el autor y con `paid_on` igual a hoy en la zona de la clínica. Los
demás, `403` `/errors/payment-annulment-forbidden`. El orden es motivo (`400`, validación del cuerpo), existencia (`404`),
permiso (`403`) y ya anulado (`409`); el `UNIQUE` de la anulación queda como red en la base. Cada pago de la cuenta viene con `annullable` calculado por
el servidor, así el front no repite la regla.

Los `balance_after` de pagos posteriores no se recalculan: cada constancia dice lo que valía al emitirse.

### D5. API y caja

| Endpoint | Quién |
|---|---|
| `GET /patients/{id}/account` → saldo, `charges[]`, `payments[]` | miembro |
| `POST /patients/{id}/payments` | miembro |
| `POST /patients/{id}/payments/{paymentId}/annulment` | miembro, según D4 |
| `GET /cash-register?date=` → totales, `payments[]`, `previousDayAnnulments[]` | `ADMIN` (`@PreAuthorize`) |

La caja excluye del total todo pago anulado, cuando sea que se haya anulado. Por eso un día pasado puede bajar si
después se anula uno de sus pagos; la lista aparte de anulaciones deja ver el porqué el día en que ocurrió.

Límites: `billing → patient` (por `PatientNotFoundException`); lee la persistencia de `treatment`, como ya hace
`treatmentplan`.

### D6. El PDF se genera en el navegador con `jspdf`

Una función pura arma el contenido de la constancia (`receiptContent`) y otra lo dibuja (`renderReceiptPdf`). Se prueba la
primera a fondo y de la segunda que produce un PDF. `jspdf` se importa de forma dinámica al abrir la constancia: no pesa en
el arranque. Sus fuentes estándar cubren tildes y ñ. El archivo se llama `constancia-<id>.pdf`, sin el nombre del paciente;
el número es el id del pago, como el del presupuesto.

- Clínica y logo llegan como en el presupuesto impreso: nombre de `useSessionStore` y logo de `useBrandingStore`, los dos
  en `src/store`, que no es un módulo. No se importa `modules/branding` ni hace falta declararlo en `ALLOWED`.
- El logo es una URL `https` externa: el PDF necesita **leer** sus bytes, y el servidor del logo puede negarlo (CORS) o
  servir un formato no admitido (solo PNG y JPEG). Con cualquier fallo, o tras 3 s, sale sin logo.
- **Aspecto** (rediseñado el 2026-12-15 tras la prueba manual; antes era una lista en A5 con colores fijos): color y logo
  de la clínica, o su inicial si no hay logo; monto destacado y en letras (`amountInWords`), datos en dos columnas, quién
  registró el pago y "ANULADO" cruzado sobre la hoja. El ancho es el de una A5 y el alto, el del contenido.
- El color viaja en `useBrandingStore.brandColor`: las variables CSS de la pantalla cambian con el modo oscuro y el papel
  es siempre claro. Los presets ya garantizan el contraste del color sobre blanco.
- **Descartado por ahora: dirección, teléfono y RUC de la clínica.** Dentdesk no los guarda; piden su propio change.
- **Descartado: generarlo en el backend.** Más carga en un servidor chico, sin ninguna ganancia.
- **Descartado: `@react-pdf/renderer`.** Más pesado, para una hoja con diez líneas.
- **Descartado: "Guardar como PDF" del navegador.** No da un archivo que compartir.

### D7. Compartir por capacidad del dispositivo, no por tipo

El diálogo de la constancia prepara el PDF **al abrirse**, y los botones se habilitan cuando está listo: `navigator.share` debe
llamarse justo tras el toque, y generar el PDF en ese momento podría perder el permiso del gesto.

- **Compartir**: solo si `navigator.canShare({ files })`. `AbortError` (cancelado) se ignora.
- **Descargar PDF**: siempre.
- **Abrir WhatsApp**: `https://wa.me/<dígitos>` en pestaña nueva con `noopener`, si el teléfono empieza con `+` y tiene
  entre 8 y 15 dígitos (el backend admite teléfonos viejos sin código). No adjunta el archivo: el diálogo lo dice.

El teléfono sale de la ficha (`isMinor` → responsable). El texto: "Hola, te compartimos la constancia de tu pago en
<clínica>."

### D8. Pantallas

- **Cuenta**: `/patients/:id/account` dentro del shell, en la sección `patients`, con botón "Cuenta" en la ficha. Saldo
  arriba ("Debe", "A favor" o "Al día"), "Registrar pago" y la lista única de movimientos. Al registrar un pago se
  ofrece su constancia.
- **Caja**: sección nueva `cash-register` (`/cash-register`, `ADMIN`) en `sections.ts`, de donde salen menú y rutas.
- Módulo `patient-billing` con `ALLOWED: ["patients", "treatments"]`. La clave de la cuenta cuelga de
  `TREATMENT_KEYS.all`, como los planes: registrar o anular un tratamiento refresca la cuenta.
- Los movimientos usan texto y signo, no solo color, para distinguir cargo, pago y anulado.

## Risks / Trade-offs

- **[El nombre del procedimiento llega a personal sin capacidad clínica]** → Corte mínimo hecho en la consulta (D2),
  test que recorre la respuesta entera y ADR-0023, que
  deja pendiente contrastarlo con el COP antes del primer paciente real.
- **[La constancia viaja por WhatsApp, a un teléfono quizá compartido]** → Sin tratamientos en el PDF ni montos en el texto;
  lo envía una persona, no el sistema. Una vez enviado no se retira.
- **[Un `MEMBER` cobra y anula el mismo día para quedarse el efectivo]** → No se impide, queda a la vista: la caja
  muestra las anulaciones con motivo y autor.
- **[La caja de un día pasado puede cambiar]** → Aceptado en el MVP (D5); un cierre de caja sería otro change.
- **[`jspdf` trae dependencias opcionales que no usamos]** → El import dinámico las deja fuera del arranque; se verifica
  el tamaño del bundle inicial.

## Migration Plan

`V36` solo crea tablas y una función de trigger propia: no lee ni cambia filas, así que el dueño no superusuario de Neon
la aplica (`MigrationsAsNonSuperuserOwnerIT` lo ejercita; si fallara en Neon, el deploy se detiene y queda la versión
anterior). Tras el release se comprueba en Neon lo que el test no reproduce: los roles con las consultas de
`docs/deployment.md` §4.2, y RLS forzada, triggers y permisos de las dos tablas. Los tratamientos existentes aparecen como cargos al desplegar (solo datos falsos). Volver atrás es
redesplegar la versión anterior: las tablas nuevas quedan sin uso.
