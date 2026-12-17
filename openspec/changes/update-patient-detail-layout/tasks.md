# Tasks: update-patient-detail-layout

Solo frontend. Sin tareas de backend: no cambian la API, el contrato ni la base.

## 1. Core

- [x] 1.1 `Breadcrumbs` genérico en `core/components` (design D5): `<nav aria-label="Ubicación">`, flecha en el
  primero, `aria-current="page"` en el último, separadores ocultos al lector de pantalla. Con su test.
- [x] 1.2 `InfoCard`/`InfoRow`: props opcionales `icon`, `ruled`, `bare`, `badge`, `columns` y `emptyLabel`, y
  `InfoGroup` para los pares (design D6). Sin las props, igual que hoy. Con su test (valor vacío con y sin
  `emptyLabel`; `InfoGroup` con uno y dos hijos).
- [x] 1.3 `ConfirmDialog`: prop opcional `onCloseAutoFocus` que pasa a su `DialogContent` (design D4). Los usos
  actuales no cambian.

## 2. Pantalla de la ficha

- [x] 2.1 `PatientDetail`: migas "Pacientes › Ficha del paciente" con `patientsListPath()` (design D5).
- [x] 2.2 Tarjeta de identidad: avatar cuadrado, nombre con `min-w-0`/`break-words`, "Menor de edad", estado y edad;
  Editar + Dar de baja (activo) o Editar + Reactivar (dado de baja), mitad y mitad en celular. "Dar de baja" ya no
  se deshabilita durante la baja; tras una baja exitosa el foco va a "Reactivar" con `onCloseAutoFocus` y un `ref`
  (design D4, D7).
- [x] 2.3 "Módulos del paciente": `section` `@container` y `nav aria-label="Módulos del paciente"` con los seis
  accesos en orden, `grid-cols-2 @xl:grid-cols-3 @4xl:grid-cols-6`, ícono al lado del nombre, `min-h-11`. Quitar
  `DOC_LINK_MOBILE` y el grupo de acciones viejo (design D2, D3).
- [x] 2.4 "Información general": `InfoGroup` de Datos personales + Contacto; aviso de teléfono compartido;
  `InfoGroup` de Responsable (si hay) + Contacto de emergencia (Nombre, Parentesco, Teléfono); fecha con
  `longCalendarDateLabel` y "No registrado" si falta; vacíos "No registrado" (design D6, D7).
- [x] 2.5 Anamnesis: tres columnas en escritorio; si está congelada, título "Anamnesis al dar de alta", marca
  "Solo lectura", nota y botón "Ir a Consultas" (`consultationNotesPath`); si no, "Anamnesis" sin nada de eso.
- [x] 2.6 Revisar que no queden colores, tamaños o fuentes literales (solo tokens).

## 3. Tests (derivados de los Scenario)

- [x] 3.1 Reemplazar en `PatientDetailScreen.test.tsx` el test de `add-patient-billing` D8 por uno que verifique los
  seis módulos dentro de "Módulos del paciente", en orden y con sus `href` (Scenarios: Cada módulo lleva a su
  página; Nombres accesibles).
- [x] 3.2 Test: con `sessionStorage` sembrado con un listado filtrado (búsqueda, página e inactivos), "Pacientes" en las
  migas enlaza a esa misma URL; y "Ficha del paciente" es la página actual (Scenarios: Volver al listado desde las
  migas; Nombres accesibles).
- [x] 3.3 Test: paciente activo muestra Editar y Dar de baja, sin Reactivar (Scenario: Acciones de un paciente
  activo).
- [x] 3.4 Test: Dar de baja abre la confirmación; cancelar con el botón y con Escape no llama a la API y el foco
  vuelve a "Dar de baja", habilitado (Scenario: Dar de baja sigue pidiendo confirmación).
- [x] 3.5 Test con MSW respondiendo error a la baja (un 4xx/5xx y un error de red): mensaje visible, confirmación
  abierta y habilitada con el foco dentro, ficha activa (Scenario: Falla al dar de baja).
- [x] 3.6 Test: paciente dado de baja muestra Editar y Reactivar, sin Dar de baja; y tras una baja exitosa aparece
  Reactivar con el foco en él (Scenario: Paciente dado de baja).
- [x] 3.7 Test de datos: "No registrado" en un dato vacío, en una fecha de nacimiento ausente y en una lista de
  anamnesis vacía; "19 de enero de 2019", orden Nombre/Parentesco/Teléfono en
  emergencia, sin grupo Responsable cuando no hay (Scenarios: Dato vacío; Fecha de nacimiento legible; Orden del
  contacto de emergencia; Paciente sin responsable).
- [x] 3.8 Test de anamnesis congelada ("Solo lectura" e "Ir a Consultas" con su `href`) y no congelada (sin ninguno)
  (Scenarios: Anamnesis congelada; Anamnesis todavía editable).
- [x] 3.9 Mantener en verde los tests actuales del aviso de teléfono compartido (Scenario: Teléfono compartido).

## 4. Cierre

- [x] 4.1 `pnpm --filter dentdesk-frontend validate` en verde.
- [x] 4.2 `openspec validate update-patient-detail-layout --strict` en verde.
- [x] 4.3 Levantar la app del worktree en su propio puerto (backend y frontend de esta rama) antes de pedir la prueba.
- [x] 4.4 Comparar contra el prototipo de Figma en celular y escritorio.
- [x] 4.5 Tema claro y oscuro, y con un color de marca distinto del predeterminado.
- [x] 4.6 Verificación manual de layout: 360 px (módulos de a dos, nombre largo, pares uno bajo otro), 768 px y
  1024 px con la barra contraída y expandida (de a tres, nombres sin cortar), 1280 px con la barra expandida y
  contraída (seis en fila, pares lado a lado) (Scenarios: Módulos con poco ancho / con ancho medio / con ancho
  amplio; Nombre largo; Datos agrupados en pares; jsdom no mide el layout).
