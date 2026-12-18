# Proposal

## Why

Dentdesk ya cubre la operación diaria de una clínica, pero no tiene forma de cobrarle: no sabe quién pagó ni hasta
cuándo, y lo único que existe es un estado `SUSPENDED` que nadie puede asignar y que cortaría también la lectura de las
historias clínicas. Es el paso 5 del corte MVP para vender (`docs/vision.md` §2.1).

## What Changes

- **Prueba de 30 días** para toda clínica nueva, con todo habilitado. Las clínicas que ya existen reciben 30 días desde
  que esto llega a producción.
- **Pagos por transferencia**, registrados por el administrador de plataforma: plan, monto, meses cubiertos, fecha y
  número de operación. Pagar antes de tiempo no pierde días.
- **Días de cortesía** con motivo, sin cobro. Sirven también para extender una prueba.
- **Corrección sin borrar**: un periodo mal registrado se anula con motivo.
- **Gracia de 7 días** tras el vencimiento, con todo habilitado y aviso al `ADMIN`.
- **Solo lectura por impago**: terminada la gracia, la clínica consulta e imprime todo, pero no registra nada. Se
  reactiva al registrar el pago, sin volver a iniciar sesión.
- **Planes cerrados** que habilitan módulos. Nace uno, **Básico**, con todo lo construido hoy; el sistema ya puede
  responder si una clínica tiene un módulo, para cuando existan radiografías o comprobantes electrónicos.
- **Aviso y pantalla "Suscripción"** en la clínica: estado, fecha de vencimiento, plan y pagos, solo para el `ADMIN`.
  El resto del personal ve el aviso únicamente cuando la clínica está en solo lectura.
- **Script de operación** para listar clínicas por vencimiento, registrar pagos y cortesías, y anular.

## Capabilities

### New Capabilities

- `subscriptions`: lo que la clínica paga por usar Dentdesk: prueba, periodos pagados o de cortesía, planes y módulos,
  gracia, solo lectura por impago y avisos.

### Modified Capabilities

Ninguna. El login, el alta de clínicas y `Organization.status` se comportan igual que hoy.

## Non-goals

- **Pantalla de plataforma** (login propio, lista, registrar pagos, suspender, alta de clínicas): es el change siguiente.
  Aquí se opera con el script.
- **Suspender o cerrar una clínica** (`SUSPENDED`) y corregir el mensaje de login que hoy la confunde con una contraseña
  equivocada: van con la pantalla.
- Pasarela de pago, cobro automático y comprobante tributario de Dentdesk a la clínica.
- Construir módulos extra, su bloqueo y sus cupos (por ejemplo, GB de radiografías): cada uno trae los suyos.
- Cambiar de plan a mitad de un periodo, prorrateos y devoluciones.
- Avisos por correo o WhatsApp.
- Exportar los datos de la clínica, que sigue pendiente antes del lanzamiento.
- Deshabilitar botón por botón en solo lectura: el aviso queda fijo y el servidor rechaza con un mensaje claro.

## Impact

- **Base**: migración `V37` con cuatro tablas y una columna nueva en `organizations`. No modifica datos de negocio.
- **Backend**: dominio `service.subscription`, control central de escrituras, endpoints de plataforma y de la clínica,
  contrato OpenAPI. Toda escritura de una clínica suma una consulta corta.
- **Frontend**: módulo `subscriptions`, aviso en el marco de la app y sección "Suscripción" para el `ADMIN`.
- **Operación**: `scripts/clinic-subscription.ps1` y guía en `docs/deployment.md` §11.
- **Docs**: `ADR-0024` (incluido en este propose): solo lectura por impago y acceso de la plataforma bajo RLS.
- **Fuera del código**: un abogado debe confirmar cómo decir en el contrato la limitación por impago, y un contador, qué
  comprobante emite Dentdesk por cada pago. No bloquea construir; sí el primer cliente real.
