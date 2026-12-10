## Why

Un presupuesto aceptado hoy solo existe en la pantalla: el paciente no se lleva nada y la clínica no tiene un papel
firmado que mostrar ante un reclamo ("nunca acepté ese monto"). La firma del paciente en el sistema llega con el
consentimiento informado (`ADR-0016` D6), pero mientras tanto la práctica de las clínicas es un presupuesto impreso
que el paciente (o su tutor) firma a mano. Es la opción A decidida al cerrar `treatment-plans`
(`docs/vision.md`, sección de capacidades): chico, solo frontend, con datos que ya existen.

## What Changes

- **Abrir el presupuesto para imprimir** ("Presupuesto") en un plan cuyo presupuesto fue presentado: `PRESENTADO`, `ACEPTADO` y los cerrados
  que llegaron a aceptarse (`FINALIZADO`, `ABANDONADO`). No en `BORRADOR` (los precios aún cambian) ni en `ANULADO`
  (nunca rigió).
- Abre una **vista de documento** del presupuesto, sin la navegación de la app, pensada para A4 y blanco y negro, que
  se imprime con el diálogo del navegador (que también permite "Guardar como PDF").
- El documento lleva:
  - **Encabezado**: nombre y logo de la clínica; sin logo propio, solo el nombre (nunca el logo de Dentdesk).
  - **Paciente**: nombre, documento y edad; si es menor, el tutor con parentesco y documento.
  - **Presupuesto**: número, fecha de presentación, ítems (procedimiento, código, ubicación, precio) y total.
  - **Estado**: en uno aceptado, la fecha de aceptación, el monto aprobado y el profesional firmante (nombre y COP);
    en uno cerrado, su estado visible ("Finalizado", "Abandonado").
  - **Nota al pie fija**: los precios pueden variar si aparecen hallazgos no previstos; cualquier cambio se presenta
    como un nuevo presupuesto. Sin plazo de vigencia.
  - **Firmas**: "Paciente" (o "Paciente o tutor" si es menor) y "Profesional"; en un presupuesto solo presentado la
    del profesional es una línea en blanco con "Nombre" y "COP" para completar a mano.
- Imprimir no cambia nada en el sistema: no registra quién imprimió ni cuándo, y no cambia el estado del plan.

## Capabilities

### New Capabilities
<!-- ninguna -->

### Modified Capabilities
- `treatment-plans`: requirement nuevo, **presupuesto imprimible** (qué planes lo ofrecen y qué lleva el documento).
  El acceso no cambia: quien no puede ver los planes del paciente (sin capacidad clínica) tampoco puede imprimirlos.

## Non-goals

- **Datos fiscales y de contacto de la clínica** (dirección, teléfono, RUC): no existen en el modelo. Llegan cuando
  alguien los necesite de verdad (comprobantes SUNAT en `patient-billing`, después del MVP).
- **Texto de condiciones o vigencia configurable por clínica**: el texto es fijo; configurable es otro change con
  backend.
- **Firma digital del paciente** y **subir la copia firmada** al plan: con el consentimiento informado (necesita
  `images`), `ADR-0016` D6.
- **PDF generado en el servidor** o librerías de PDF: el navegador imprime y guarda como PDF.
- **Avance, realizado y saldo** en el papel: es un presupuesto, no un estado de cuenta (`patient-billing`).
- **Registrar la impresión** (auditoría de quién imprimió): no hay requisito normativo verificado que lo pida.
- **Adendas**: `update-treatment-plans`. Cuando existan, cada bloque se imprimirá por separado con este mismo
  documento; hoy hay un solo bloque.

## Impact

- **Frontend** (`modules/frontend`): componente de documento en `modules/treatment-plans/components/`, una ruta nueva
  de la vista de impresión fuera de `AppLayout` (bajo `RequireAuth` con los roles de la sección `patients`), la acción
  en `TreatmentPlanCard`, estilos de impresión (`@media print`) y tests. Reusa las queries de React Query de la ficha del paciente (`PATIENTS_KEY`) y de sus planes (`PLAN_KEYS`), `isMinor` de `patients`,
  el nombre de la organización de la sesión y el logo del store de branding.
- **Backend, API, base de datos**: sin cambios. Todos los datos ya llegan en `listTreatmentPlans` y en la ficha del
  paciente.
- **Docs**: `docs/vision.md` (estado de la capacidad). `docs/domain.md` no cambia: no hay entidad ni regla de
  dominio nueva.
