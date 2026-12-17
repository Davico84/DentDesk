# Proposal: update-patient-detail-layout

## Why

La ficha del paciente creció un enlace por change (Historia Clínica, Consultas, Odontograma, Plan, Tratamientos y,
con `add-patient-billing`, Cuenta) y hoy se lee mal, sobre todo en el celular:

- Cinco documentos en una grilla de dos columnas dejan "Tratamientos" sola en la última fila.
- "Cuenta" está con las acciones, con otra forma (ícono al costado, no arriba) que los documentos.
- Tres estilos de botón conviven: documentos con borde, "Editar" sin borde y "Dar de baja" sin ícono.
- Seis tarjetas de datos apiladas, sin íconos ni agrupación, y la fecha de nacimiento en formato ISO
  (`2019-01-19`).
- En el celular la cabecera ocupa casi una pantalla entera (~600 px) antes de los datos personales.

El rediseño sale de un prototipo hecho por el usuario en Figma Make (capturas en celular y escritorio revisadas al
proponer). Ningún requirement fija hoy cómo se ve la ficha (solo el design D5 de `update-responsive-layout` y el D8
de `add-patient-billing`), así que cada change la fue ajustando sin una regla común.

## What Changes

Toda la pantalla de la ficha (`/patients/:id`), de arriba abajo:

- **Migas** "Pacientes › Ficha del paciente", donde "Pacientes" vuelve al listado conservando la búsqueda.
- **Tarjeta de identidad**: avatar, nombre, "Menor de edad" si aplica, estado y edad; a la derecha **Editar**
  (acción principal) y **Dar de baja** (secundaria, con ícono), ambas visibles. Con el paciente dado de baja,
  **Reactivar** toma el lugar de Dar de baja como acción principal.
- **"Módulos del paciente"**: seis accesos iguales —ícono al lado del nombre— en este orden: Historia Clínica,
  Consultas, Odontograma, Plan, Tratamientos y Cuenta. Dos columnas en celular, tres en anchos medianos y una fila
  de seis en escritorio; nunca una fila incompleta.
- **"Información general"**: los datos en pares dentro de un mismo recuadro —Datos personales con Contacto,
  Responsable con Contacto de emergencia—, lado a lado en escritorio y uno bajo otro en celular. Cada grupo con su
  ícono y filas separadas por línea. Fecha de nacimiento larga ("19 de enero de 2019"); dato vacío como
  "No registrado". Emergencia en el orden Nombre, Parentesco, Teléfono.
- **Anamnesis congelada**: etiqueta "Solo lectura", los tres datos en tres columnas en escritorio y botón
  **"Ir a Consultas"** en vez del enlace dentro del texto.
- "Cuenta" deja de ir con las acciones: se suma a los módulos, en el último lugar. Revierte la ubicación que decidió
  `add-patient-billing` D8 (ver design D3).
- Se mantienen, aunque el prototipo no los muestra: el aviso de teléfono compartido, el estado dado de baja y la
  confirmación de la baja.
- Solo frontend: sin cambios en la API, el contrato, la base ni la lógica (hooks, mutaciones, rutas).

## Capabilities

### New Capabilities

_Ninguna._

### Modified Capabilities

- `patients`: se agregan dos requirements sobre cómo se presenta la ficha (accesos y acciones; datos). El
  comportamiento de editar, dar de baja y reactivar no cambia.

## Non-goals

- La barra lateral y la cabecera de la app del prototipo (secciones, menú de usuario): no son parte de este change.
- Los colores del prototipo: se usan los tokens de marca de cada clínica.
- El ícono de diente del prototipo para Odontograma: la versión de `lucide-react` instalada no lo trae; se mantiene
  el actual.
- **Barra de pestañas fija** en todas las páginas del paciente: change aparte.
- Un resumen en la cabecera (saldo, próxima cita, alertas).
- Cambiar permisos por rol, renombrar secciones o tocar el formulario de edición.

## Impact

- `modules/frontend/src/modules/patients/components/PatientDetail.tsx`: la pantalla, reescrita por secciones.
- `modules/frontend/src/modules/core/components/InfoCard.tsx`: props opcionales (ícono, filas con línea, texto para
  el dato vacío) y un contenedor de pares. Los otros usos (`ReceiptDialog`, `PatientForm`) no cambian.
- `modules/frontend/src/modules/core/ui/confirm-dialog.tsx`: prop opcional `onCloseAutoFocus`, para dejar el foco en
  "Reactivar" tras una baja (design D4). Los usos actuales no cambian.
- `modules/frontend/src/screens/patients/PatientDetailScreen.test.tsx`: se reemplaza el test que exige "Cuenta" fuera
  de los documentos y se suman los de las secciones nuevas.
- Estándares que aplican: `docs/frontend.md` (§1 y §4.1, tokens y componentes de `core`).
