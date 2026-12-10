## Context

Ver `proposal.md` (Why). Estado actual que condiciona el diseño:

- `TreatmentPlanResponse` (vía `listTreatmentPlans`) ya trae todo lo del presupuesto: bloques con `number`,
  `presentedAt`, `acceptedAt`, `signer` (`fullName` + COP, solo en aceptados), `approvedAmount`, `total` e ítems con
  procedimiento, código, ubicación y precio. La ficha del paciente (`PatientResponse`) trae documento, fecha de
  nacimiento y tutor.
- El nombre de la clínica está en la sesión (`user.organizationName`) y el logo en `useBrandingStore` (`logoUrl`).
  `OrgLogo` cae al logo **del producto** si no hay logo propio: correcto en la app, incorrecto en un papel de la clínica.
- No existe nada de impresión en el frontend: ni `@media print` ni rutas de documento. Todas las pantallas de paciente
  viven dentro de `AppLayout` (barra lateral y cabecera).
- El modo oscuro es la clase `dark` en `<html>` y `ThemeManager` inyecta las variables por marca para `:root` y `.dark`.
- Leer planes exige capacidad clínica: la API responde `403` con motivo y la UI ya lo pinta con `PlanAccessDenied`.

## Goals / Non-Goals

**Goals:**
- Un documento que se imprima bien en A4 desde cualquier navegador de escritorio, en blanco y negro, aunque la app
  esté en modo oscuro.
- Cero cambios de backend, API o base: el documento se arma con las queries que ya existen.
- Que las adendas (`update-treatment-plans`) puedan imprimir cada bloque con el mismo componente.

**Non-Goals:**
- Paginación fina (encabezado repetido por página, numeración "1 de 2"): un presupuesto típico entra en una hoja; si
  hay muchos ítems, la tabla parte en páginas con el comportamiento por defecto del navegador.
- Imprimir desde el celular con un resultado cuidado: se puede, pero no se prueba como objetivo.

## Decisions

### D1. Ruta de documento propia, fuera de `AppLayout`

`/patients/:id/treatment-plan/:planId/budget`, declarada bajo `RequireAuth` con los roles de la sección `patients`
(el mismo `section("patients", …)`) pero **fuera** de `AppLayout`: la página es solo el documento más una barra
"Imprimir / Volver" que no se imprime (`print:hidden`). Se abre en la **misma pestaña** desde `TreatmentPlanCard`.

- En la tarjeta, el enlace dice **"Presupuesto"** (icono de impresora, variante `ghost`, primero en la fila de
  acciones). *Cambio respecto de lo previsto* ("Imprimir presupuesto" en `outline` al final): el enlace navega a la
  hoja, no imprime, y con el mismo peso que Finalizar o Abandonar competía con las acciones que cambian el estado.

- *Alternativa descartada*: imprimir la pantalla del plan con `@media print` escondiendo la navegación. La pantalla del
  plan muestra avance, acciones y estados que no van al papel; esconder todo eso por CSS acopla dos diseños en un solo
  árbol y se rompe en cuanto la pantalla cambie.
- *Alternativa descartada*: abrir en pestaña nueva (`target="_blank"`). Duplica la sesión en memoria (Zustand y React
  Query arrancan vacíos en la pestaña nueva) y los bloqueadores de ventanas la cortan si se abre por código.
- `window.print()` **no** se dispara solo al montar: el usuario aprieta "Imprimir" cuando ve el documento cargado. Así
  no se imprime una página a medio cargar (logo pendiente) ni se dispara otra vez al volver con el historial.

### D2. El plan se identifica por id, y se imprime el bloque presentado

El documento carga `listTreatmentPlans(patientId)` (misma query y clave que la pantalla del plan, así que viene de
caché si se llega desde ahí) y busca el plan por `planId` entre el vivo y el historial. Imprime **el bloque 1**, el
único que existe hoy. Con adendas, la ruta ganará el número de bloque; no se agrega ahora un parámetro que no tiene
uso.

- Plan inexistente o de otro paciente: el estado vacío "Presupuesto no encontrado" con enlace al plan.
- Plan en `BORRADOR` o `ANULADO` (p. ej. URL escrita a mano): el mismo estado vacío; el documento nunca muestra un
  presupuesto que no rigió.
- `403`: `PlanAccessDenied`, igual que la pantalla del plan.

### D3. Qué estados ofrecen imprimir: una sola función

`canPrintBudget(status)` en `planDisplay.ts` (junto a `planActions`) decide para el botón y para la ruta: verdadero en
`PRESENTADO`, `ACEPTADO`, `FINALIZADO`, `ABANDONADO`. Un solo lugar para que botón y ruta no diverjan.

### D4. Encabezado: logo propio o nada

Componente de documento con `<img>` del `logoUrl` de la clínica; si no hay logo, o la imagen falla, **no** se muestra
imagen (solo el nombre). No se reusa `OrgLogo` porque su caída es al logo de Dentdesk (design.md D7 del change de branding, correcto
en la app). No se extrae un genérico a `core`: es un solo uso.

### D5. Colores de impresión: fijos y neutros, a propósito

El documento usa **negro sobre blanco y grises neutros** de Tailwind (`text-black`, `bg-white`, `border-neutral-*`),
no los tokens de marca. Es una excepción deliberada a "solo tokens" (`docs/frontend.md`): el papel no se tematiza,
debe salir igual en modo oscuro y con cualquier preset de marca, y en blanco y negro. Además, en impresión se
neutraliza el tema oscuro en sus tres capas, porque las tres pintan fondo oscuro:

- `@media print` en `globals.css` fija `color-scheme: light` para `html` **y `html.dark`**: la regla existente
  `html.dark { color-scheme: dark }` tiene más especificidad que un `html` suelto y ganaría.
- El mismo bloque pone fondo blanco y texto negro en `html`, `html.dark` y `body` (el `body` usa `bg-background`).
- El contenedor raíz de `RootLayout` (`min-h-screen bg-background`) gana `print:bg-white print:text-black`: está
  entre el `body` y el documento, así que sin esto su fondo oscuro rodea la hoja.

Esto no se puede afirmar en jsdom (no aplica `@media print`): se verifica en la prueba manual con la app en oscuro,
en la vista previa de impresión con "gráficos de fondo" activado, que es cuando el navegador sí imprime fondos.

- *Alternativa descartada*: quitar la clase `dark` del `<html>` al montar y devolverla al desmontar. Es un efecto
  global con estado que hay que restaurar, y la vista previa en pantalla igual debería verse como el papel.

### D6. Formato de los datos

- Montos con `formatPen` y ubicación con `locationLabel` de `treatments` (ya es dependencia permitida de
  `treatment-plans` en el mapa de `eslint-plugin-boundaries`).
- Edad: años cumplidos a la fecha de impresión, calculados igual que `isMinor` de `patients`; se agrega `ageInYears`
  junto a `isMinor` en `patients/schemas/patient.ts` y `isMinor` pasa a usarla (una sola regla de edad). El rótulo
  "Paciente o tutor" usa `isMinor`.
- Fechas de presentación y aceptación en la **hora local** del navegador, en formato largo ("4 de diciembre de 2026"), con `instantDateLabel` de `budgetDisplay.ts`. *Cambio respecto de lo previsto* (`calendarDateLabel` como la tarjeta): esa función recorta el ISO en UTC, y en Lima lo que pasó después de las 19:00 sale con fecha del día siguiente; en un papel firmado la fecha importa. La tarjeta del plan no se toca en este change.
- La edad lee `YYYY-MM-DD` como fecha **local** (`parseCalendarDate`): `new Date("YYYY-MM-DD")` es medianoche UTC, que en Lima cae el día anterior y adelantaba un día los cumpleaños, también en `isMinor` (un paciente que cumplía 18 mañana figuraba mayor hoy). Corregido junto con la unificación de la regla de edad. La validación de `birthDate` del formulario pasa a usar la misma lectura: `new Date` aceptaba una fecha imposible (`2008-02-30`) corriéndola al mes siguiente, la fecha pasaba la validación pero la edad salía vacía y el responsable del menor dejaba de exigirse. Nacido un 29 de febrero cumple el 1 de marzo en año no bisiesto, igual que `Period.between` del backend.
- Número del presupuesto: `N° <planId>-<número de bloque>` (p. ej. `N° 42-1`): identifica el papel sin inventar una
  numeración nueva.

- Un **404** del paciente o de sus planes (paciente inexistente o de otra clínica) es "Presupuesto no encontrado", no un error de carga; el error de carga queda para la red y el servidor.

### D7. Datos que el documento no muestra

`realizedAmount`, `pendingAmount`, el progreso de ítems y el `closeReason` no se imprimen (spec: sin avance ni saldo).
Del estado cerrado solo va el rótulo ("Finalizado", "Abandonado").

## Risks / Trade-offs

- **[Riesgo] El navegador agrega encabezado/pie propio** (URL, fecha) según su configuración. → Se documenta en la
  ayuda de la barra ("desactivá encabezados y pies en el diálogo"); `@page { margin }` no lo controla en todos los
  navegadores.
- **[Riesgo] El logo externo no carga a tiempo** al imprimir. → El usuario imprime a mano (D1), cuando ya ve el logo;
  si falla, sale solo el nombre (D4).
- **[Trade-off] Colores fijos (D5)** fuera del sistema de tokens: acotados al componente del documento y comentados
  ahí; un lint futuro de "sin colores fijos" debe exceptuarlo.
- **[Trade-off] Sin datos de contacto de la clínica**: el papel identifica a la clínica solo por nombre y logo hasta
  que existan esos datos (Non-goals del proposal).
