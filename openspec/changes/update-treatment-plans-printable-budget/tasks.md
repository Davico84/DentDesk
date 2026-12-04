## 1. Frontend: reglas y datos

- [ ] 1.1 `canPrintBudget(status)` en `treatment-plans/utils/planDisplay.ts` (D3): verdadero en `PRESENTADO`, `ACEPTADO`, `FINALIZADO`, `ABANDONADO`. Test unitario por estado (scenarios "Plan presentado", "Plan cerrado que llegó a aceptarse", "Borrador o anulado")
- [ ] 1.2 `ageInYears(birthDate)` en `patients/schemas/patient.ts` y `isMinor` reescrita sobre ella (D6). Tests: cumpleaños hoy, mañana y fecha inválida; los tests existentes de `isMinor` siguen en verde

## 2. Frontend: documento del presupuesto

- [ ] 2.1 Componente del documento en `treatment-plans/components/` (un archivo por componente): encabezado con nombre de la clínica y logo propio o nada (D4); paciente con documento y edad, y tutor si es menor; número `N° <planId>-<bloque>` y fecha de presentación; tabla de ítems (procedimiento, código, ubicación con `locationLabel`, precio con `formatPen`) y total; rótulo del estado si está cerrado; nota fija al pie; colores fijos neutros con comentario de la excepción (D5)
- [ ] 2.2 Firmas: "Paciente" o "Paciente o tutor" (`isMinor`); aceptado → fecha de aceptación, monto aprobado y firmante con nombre y "COP …"; solo presentado → líneas en blanco de nombre y COP, sin fecha de aceptación ni monto aprobado
- [ ] 2.3 Tests del documento (Vitest + Testing Library), uno por scenario: documento de un presupuesto presentado (dos ítems, total S/ 190.00, nota), clínica sin logo (solo nombre, sin logo de producto), paciente menor (tutor con parentesco y documento, "Paciente o tutor"), sin avance ni saldo (plan aceptado con un ítem realizado no muestra progreso ni pendiente), aceptado (fecha, monto aprobado, nombre y COP), solo presentado (líneas en blanco)

## 3. Frontend: ruta, acción e impresión

- [ ] 3.1 `PATHS.TREATMENT_PLAN_BUDGET` (`/patients/:id/treatment-plan/:planId/budget`) bajo `section("patients", …)` y **fuera** de `AppLayout` (D1); screen de una línea en `screens/treatment-plans/`
- [ ] 3.2 Feature de la vista: carga el paciente y `listTreatmentPlans` (mismas claves de caché), busca el plan por id; barra "Imprimir" (`window.print()`, solo al apretarla) y "Volver al plan", con `print:hidden` y la ayuda de desactivar encabezados y pies del navegador; estados: cargando, "Presupuesto no encontrado" (id inexistente, otro paciente, `BORRADOR`/`ANULADO`), `PlanAccessDenied` en `403` (D2)
- [ ] 3.3 "Imprimir presupuesto" en `TreatmentPlanCard`, solo si `canPrintBudget`, para el plan vivo y los del historial
- [ ] 3.4 Impresión en modo oscuro (D5): `@media print` en `styles/globals.css` con `color-scheme: light` para `html` y `html.dark`, fondo blanco y texto negro en `html`, `html.dark` y `body`, márgenes de `@page` A4; `print:bg-white print:text-black` en el contenedor raíz de `RootLayout`. Test de `RootLayout`: el contenedor lleva las clases de impresión
- [ ] 3.5 Tests con MSW de la vista y la tarjeta: la tarjeta ofrece imprimir en presentado y en un finalizado y un abandonado del historial, y no en borrador ni anulado; la ruta de un finalizado y la de un abandonado muestran su documento con el rótulo "Finalizado" y "Abandonado"; la ruta con un plan en borrador muestra "Presupuesto no encontrado"; `403` muestra el acceso denegado sin datos del plan; apretar "Imprimir" llama a `window.print` y no hace ninguna petición que modifique el plan (scenario "Imprimir no cambia el plan")

## 4. Cierre

- [ ] 4.1 `pnpm --filter dentdesk-frontend validate` en verde y `openspec validate update-treatment-plans-printable-budget --strict`
- [ ] 4.2 Prueba manual con datos falsos en local: imprimir (o guardar como PDF) un presupuesto presentado, uno aceptado, uno de un menor y uno de una clínica sin logo, con la app en modo claro y en oscuro; en oscuro, con "gráficos de fondo" activado en el diálogo, la vista previa no muestra ningún fondo oscuro (ni alrededor de la hoja); revisar que entra en una hoja A4 y se lee en blanco y negro
- [ ] 4.3 `docs/vision.md`: marcar el presupuesto imprimible como hecho en la entrada de `treatment-plans` (`docs/domain.md` no cambia)

## Workflow follow-up

- Revisión de Codex del proposal/spec/design (prompt en el chat) y PR del propose a `dev`.
- Al archivar: sincronizar el delta de `treatment-plans` (tres requirements agregados).
