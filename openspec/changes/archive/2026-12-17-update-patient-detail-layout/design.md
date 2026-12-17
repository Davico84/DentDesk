# Design: update-patient-detail-layout

## Context

Ver `proposal.md` (Why). La pantalla vive entera en `modules/patients/components/PatientDetail.tsx`
(`PatientDetailScreen` solo la monta). Hoy usa `PageContainer`, `InfoCard`/`InfoRow`, `ConfirmDialog`,
`Button`/`buttonVariants` (de `core`) y `PatientAvatar`, `PatientStatusBadge`, `PatientMinorBadge`, `ageLabel`,
`documentLabel`, `joinOrDash` (de `patients`). `longCalendarDateLabel` ya existe en `core/utils/dateLabel`.

Referencia visual: prototipo del usuario en Figma Make, revisado en celular (390 px), tablet (820 px) y escritorio
(1280 px). No se copia su código ni sus colores: se toma la estructura.

El ancho que le queda a la pantalla no depende solo de la ventana: `PageContainer` (`max-w-5xl`, `p-4 sm:p-6`) y la
barra lateral (`w-16` contraída, `w-60` expandida, preferencia del usuario) se lo van restando.

## Goals / Non-Goals

**Goals:** la estructura del prototipo con los componentes y tokens del proyecto; una sola forma para los accesos;
datos agrupados y legibles; ningún componente duplicado.

**Non-Goals:** cambios de rutas, permisos, contrato o hooks; la barra lateral y la cabecera del prototipo.

## Decisions

### D1. Estructura de la pantalla

```
PageContainer
  nav "Ubicación"            ← Pacientes › Ficha del paciente
  header (tarjeta)           avatar | nombre + Menor de edad / estado · edad | Editar  Dar de baja|Reactivar
  section "Módulos del paciente"   nav con 6 accesos
  section "Información general"
    InfoGroup  [Datos personales | Contacto]
    aviso de teléfono compartido (si aplica)
    InfoGroup  [Responsable (si hay) | Contacto de emergencia]
    InfoCard   Anamnesis (3 columnas en escritorio; "Solo lectura" + "Ir a Consultas" si está congelada)
  ConfirmDialog (baja, sin cambios)
```

Sin título de página "Ficha del paciente": el prototipo lo quitó en su versión final y las migas ya lo dicen. El
`h1` pasa a ser el nombre del paciente (como hoy).

### D2. Módulos: grilla que se arma según el ancho disponible (container query)

`section` con `@container`; grilla `grid-cols-2 @xl:grid-cols-3 @4xl:grid-cols-6` (`@xl` = 36rem = 576 px,
`@4xl` = 56rem = 896 px de ancho del contenedor; son los umbrales que fija el spec) (Tailwind 4 trae los container
queries de serie). 2, 3 y 6 dividen a 6, así que nunca queda una fila incompleta. Cada acceso: `Link` con
`buttonVariants({ variant: "outline" })`, ícono (`size-4`) a la izquierda del nombre, centrado, `min-h-11`, el
nombre puede envolverse sin cortar palabras.

- **Por qué el contenedor y no la pantalla:** con el ícono al costado, un acceso necesita ~150 px ("Historia
  Clínica"). Seis en fila piden ~900 px adentro (`@4xl` = 56rem = 896 px). A 1280 px con la barra expandida quedan
  ~990 px (seis en fila); a 1024 px con la barra expandida, ~740 px (tres por fila). Un corte por ventana daría
  resultados distintos en la misma pantalla según la barra.
- **Alternativa descartada — `flex-wrap` como hoy:** los anchos dependen del texto y la última fila queda incompleta.

`DOC_LINK_MOBILE` desaparece. Los íconos son los actuales (`ClipboardList`, `NotebookPen`, `Smile`,
`ClipboardCheck`, `Stethoscope`, `Wallet`); el diente del prototipo no existe en la versión de `lucide-react`
instalada y no se suma una librería ni un SVG propio por un ícono.

### D3. "Cuenta" entra en los módulos (revierte la ubicación de `add-patient-billing` D8)

D8 puso "Cuenta" con las acciones porque no es un documento clínico. La distinción se mantiene en el nombre y el
orden: el grupo pasa de "Documentos clínicos" a **"Módulos del paciente"** y "Cuenta" va **última**. La cuenta sigue
siendo administrativa: su página, sus permisos y lo que muestra no cambian. Dejarla fuera con otra forma era parte
de lo que desordenaba la cabecera, y la ponía junto a "Dar de baja".

### D4. Acciones visibles en la tarjeta de identidad

- Activo: **Editar** (`Link` con `buttonVariants()` por defecto, ícono `Pencil`) y **Dar de baja** (`Button`
  `variant="outline"`, ícono `UserX`, como en personal). La baja abre el `ConfirmDialog` actual, sin cambios en su
  texto.
- Dado de baja: **Editar** pasa a `outline` y **Reactivar** (`Button` por defecto, ícono `UserCheck`) es la principal.
- Celular: las dos acciones ocupan el ancho de la tarjeta, mitad y mitad, bajo el nombre; desde `sm` van a la
  derecha.
- Bloque del nombre con `min-w-0 flex-1` y nombre con `break-words`: un nombre largo se parte sin tapar nada.

Foco (el menú "⋯" de la versión anterior de este change queda descartado: el prototipo mantiene las acciones
visibles):

- **Cancelar o Escape:** Radix solo devuelve el foco a un `DialogTrigger`; la confirmación se abre con un `onClick`,
  así que sin ayuda el foco cae al `body` (pasa hoy también en Personal; corregido al aplicar, el test lo mostró).
  `ConfirmDialog` gana una prop opcional `onCloseAutoFocus` que pasa tal cual a su `DialogContent`; la ficha la usa
  para evitar el foco por defecto y enfocar "Dar de baja" por `ref`. Para eso "Dar de baja" **no** se deshabilita
  mientras la baja está en curso (hoy lleva `disabled={deactivate.isPending}`): el diálogo modal ya impide pulsarlo,
  y un botón deshabilitado no puede recibir el foco de vuelta.
- **Error:** la confirmación no se cierra, así que el foco sigue dentro de ella (en su botón de confirmar, que vuelve
  a habilitarse al terminar la mutación).
- **Éxito:** "Dar de baja" desaparece (lo reemplaza "Reactivar"); con la misma prop, la ficha no enfoca nada al
  cerrar y, cuando la ficha llega dada de baja, enfoca "Reactivar" por `ref`. Los usos actuales de `ConfirmDialog`
  no cambian.

**Falla de la baja:** `useDeactivatePatient` ya muestra el error con `toast.error`, y la confirmación se cierra solo
en `onSuccess`; con la falla queda abierta, `pending` vuelve a `false` y el paciente sigue activo. No hay código
nuevo: se especifica y se prueba. El cliente HTTP no define un tiempo límite, así que el spec cubre el rechazo del
servidor y la falla de conexión (ambos terminan en error), no "el servidor no responde": definir un tiempo límite
es una decisión transversal, fuera de este change.

### D5. Migas en `core`

Componente genérico `core/components/Breadcrumbs.tsx`: recibe una lista de `{ label, to? }`; el primero lleva
flecha atrás, el último es la página actual (`aria-current="page"`, sin enlace), separados por `ChevronRight`
(`aria-hidden`). `<nav aria-label="Ubicación">`. No existe hoy ninguno: no se duplica. "Pacientes" usa
`patientsListPath()`, que ya conserva búsqueda y página. Reemplaza la flecha suelta actual.

### D6. Datos: extender `InfoCard`, no duplicarlo

`InfoCard` y `InfoRow` ganan props **opcionales**; sin ellas se ven como hoy (`ReceiptDialog` y `PatientForm` no
cambian):

- `InfoCard`: `icon?: LucideIcon` (a la izquierda del título), `ruled?: boolean` (filas separadas por línea, etiqueta
  y valor en dos columnas alineadas a la izquierda, como el prototipo), `bare?: boolean` (sin borde ni fondo propios,
  para ir dentro de un `InfoGroup`), `badge?: ReactNode` (a la derecha del título: "Solo lectura") y
  `columns?: 1 | 3` (la anamnesis en tres columnas en escritorio).
- `InfoRow`: `emptyLabel?: string` (por defecto "—"). La ficha pasa "No registrado". `InfoCard` comparte `ruled` con
  sus filas por un contexto de React, para no repetir la prop en cada fila.
- `InfoGroup` (nuevo, en `InfoCard.tsx`, misma familia): un recuadro con borde que pone dos `InfoCard bare` lado a
  lado con `divide-x` desde `@3xl` del contenedor, y uno bajo otro con `divide-y` antes. Con un solo hijo (paciente
  sin responsable) ocupa todo el ancho.

`InfoCard.tsx` queda con tres componentes de una misma familia. La regla `react/no-multi-comp` aplica a
`src/screens/**` y `src/modules/*/components/**` pero excluye `src/modules/core/**`, así que `InfoGroup` puede vivir
en el mismo archivo.

Íconos de grupo: `User` (personales), `Phone` (contacto y emergencia), `Users` (responsable), `ClipboardList`
(anamnesis).

### D7. Formato de los datos

- Fecha de nacimiento: `longCalendarDateLabel` ("19 de enero de 2019"), que lee la fecha como calendario, sin zona.
  `birthDate` es opcional en el contrato: si falta, la fila muestra "No registrado" (sin llamar al formateador), y
  la edad no se muestra.
- Anamnesis: `joinOrDash` devuelve `""` para una lista vacía, y `InfoRow` con `emptyLabel` la muestra como
  "No registrado".
- Emergencia: Nombre, Parentesco, Teléfono (hoy Teléfono va antes que Parentesco).
- "Menor de edad": `PatientMinorBadge` tal cual; el borde del prototipo no se copia (tokens del proyecto).
- Avatar: `PatientAvatar` con clase para hacerlo cuadrado redondeado con borde; sin componente nuevo.

## Risks / Trade-offs

- **El test de `add-patient-billing` D8** ("Cuenta fuera de los documentos clínicos",
  `PatientDetailScreen.test.tsx`) se reemplaza: exigía la ubicación que este change revierte a propósito. Falla en
  cuanto cambia la pantalla, hasta hacer la tarea 3.1. Fuera de ese test y de `PatientDetail.tsx` no hay otros usos
  de "Documentos clínicos".
- **"Dar de baja" siempre visible** (decisión del usuario): más expuesta que en un menú, pero con su confirmación y
  reversible (archiva, no borra).
- **Cinco props opcionales en `InfoCard`**: más superficie en un componente de `core`. Alternativa descartada: un
  `InfoPanel` nuevo, que duplicaría la tarjeta de etiqueta → valor.
- **jsdom no mide el layout:** las grillas, los 44 px, los pares y el nombre largo se verifican a mano (tarea 4.6).
  Textos, orden, enlaces, acciones, foco y la falla de la baja sí tienen test automático.
