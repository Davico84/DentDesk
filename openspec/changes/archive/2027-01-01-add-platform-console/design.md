# Design: add-platform-console

## Context

Motivación y alcance en `proposal.md`. Estado actual que condiciona el enfoque:

- **Backend.** Ya existen todos los endpoints de operación: `GET /platform/organizations`,
  `GET /platform/organizations/{id}/subscription`, `POST .../subscription/payments`, `POST .../subscription/courtesies`,
  `POST .../periods/{periodId}/annulment`, `GET /platform/plans`, `PUT /platform/plans/{code}/list-price` y
  `POST /platform/organizations`. Pagos y cortesías ya son idempotentes por `requestId`.
- **Sesión de plataforma.** `POST /platform/auth/login` devuelve solo un token de acceso de 15 min (`JWT_ACCESS_TTL`), sin
  refresco ni logout. Al script le alcanzaba; a una pantalla no.
- **Sesión de clínica.** `refresh_tokens` (sin RLS, identidad global) guarda el hash, el vencimiento y la revocación; la
  cookie `refresh_token` va con `Path=/api/auth`, `HttpOnly`, `SameSite=Lax` (`RefreshCookieFactory`); dura 7 días y rota.
- **Frontend.** Un solo `axiosInstance` (mutator de orval) inyecta el token de `useSessionStore` y refresca ante `401`
  con `/auth/refresh` en single-flight. El cliente orval de plataforma ya está generado (`platform.ts`,
  `platform-subscriptions.ts`). No hay ninguna pantalla de plataforma.

## Goals / Non-Goals

**Goals:**
- Que la sesión de clínica y la de plataforma convivan en el mismo navegador sin pisarse ni servirse una a la otra.
- Reusar la API de operación tal cual: la consola no reimplementa ninguna regla de `subscriptions`.

**Non-Goals:**
- Una app o un deploy aparte para la consola.
- Cambiar la sesión de clínica (duración, rotación, cookie).

## Decisions

### D1. Tipo de sesión en `refresh_tokens`, no una tabla nueva

Migración nueva: `refresh_tokens.kind` (`CLINIC` | `PLATFORM`, `NOT NULL DEFAULT 'CLINIC'`, con `CHECK`). Las filas
existentes quedan `CLINIC`. Toda operación sobre un token concreto filtra **por hash y tipo**: el repositorio pasa a
`findByTokenHashAndKind`/`deleteByTokenHashAndKind` (también el consumo atómico de la rotación), `AuthService` usa siempre
`CLINIC` —renovación **y logout**— y `PlatformAuthService` siempre `PLATFORM`. Un token de un tipo no se encuentra ni se
borra desde el endpoint del otro, así que la separación no depende de que el path de la cookie haga su parte.

**Cambio de contraseña:** `deleteAllOfUser` sigue borrando los tokens de **los dos tipos**. Es lo que ya dice
`authentication` ("cerrar todas las demás sesiones del usuario, en todos los dispositivos y clínicas"): una identidad que
además es administradora de plataforma pierde también la consola al cambiar la clave. Se hace explícito con un
requirement propio, porque la convivencia de sesiones no alcanza a ese caso. La recuperación de contraseña ya excluye a
los administradores de plataforma.

**Borde del vencimiento:** hoy `AuthService` acepta un token cuyo `expires_at` es exactamente `now` (`isBefore`). Se
corrige a `!expiresAt.isAfter(now)` en los dos tipos, con test del borde exacto. Es un milisegundo, no cambia ningún
scenario de la clínica.

*Alternativa:* tabla `platform_refresh_tokens`. Duplica rotación, revocación y limpieza para ganar poco; el riesgo real
(cruzar tipos) lo cierra igual la columna.

### D2. 8 horas absolutas: la rotación hereda el vencimiento

El login de plataforma crea el token con `expires_at = ahora + PLATFORM_SESSION_TTL` (`PT8H`, configurable). Al rotar, el
token nuevo **copia el `expires_at` del anterior** en vez de recalcularlo. Así "8 horas desde el login, sin extender" sale
del dato, sin guardar la hora del login aparte. La cookie lleva `Max-Age` con lo que le falta al vencimiento.

El token de acceso de plataforma sigue durando `JWT_ACCESS_TTL` (15 min): la renovación vuelve a comprobar que la cuenta
siga activa y siga en `platform_admins`, así que una baja tarda como mucho 15 min en notarse.

*Alternativa:* ventana deslizante. Descartada por el user: una cookie robada serviría indefinidamente mientras se use.

### D3. Cookie propia: `platform_refresh_token`, `Path=<context-path>/platform/auth`

Mismo `HttpOnly`, `Secure` y `SameSite=Lax` que la de la clínica (`RefreshCookieFactory` gana una variante de plataforma).
Como `/api/platform/auth` no cuelga de `/api/auth` ni al revés, el navegador manda a cada endpoint solo su cookie, y las
dos sesiones conviven. Endpoints nuevos: `POST /platform/auth/refresh` y `POST /platform/auth/logout`, públicos como el
login (los autentica la cookie). `POST /platform/auth/login` sigue devolviendo `accessToken` y ahora además pone la cookie.

### D4. Un solo cliente HTTP que elige sesión por la ruta

El mutator de orval sigue siendo uno. Una función común parsea el **pathname** (no `includes()` sobre la URL entera) y
devuelve la sesión que corresponde: store, refresco y redirección. Las rutas de autenticación de **ambas** sesiones —
login, register, refresh **y logout**— quedan excluidas del reintento, para que un `401` en un logout no dispare un
refresco. El interceptor de petición mira ese resultado: las que empiezan con `/platform/` llevan el
token de un **store nuevo** `usePlatformSessionStore` (solo en memoria, como el de la clínica); el resto, el de
`useSessionStore`. Ante un `401`, el refresco también se elige por ruta y cada sesión tiene su single-flight propio.
Si falla el refresco de plataforma: se limpia solo la sesión de plataforma y se va a `/platform/login?expired=1`.

*Alternativa:* una segunda instancia de axios. Exige un segundo mutator y partir la generación de orval por tag; más
configuración para el mismo resultado.

### D5. Rutas y layout

```
/platform/login            pública (si ya hay sesión de plataforma -> /platform/clinics)
/platform                  -> /platform/clinics
/platform/clinics          lista
/platform/clinics/:id      detalle (pago, cortesía, anular)
/platform/plans            precios
```

`PlatformLayout` propio: cabecera con "Dentdesk · Plataforma", enlaces Clínicas / Precios, el correo y cerrar sesión. No
usa `AppLayout`, ni el branding de la clínica, ni `SubscriptionBanner`. La consola usa los colores por defecto de
Dentdesk, no los de ninguna clínica. La guarda de rutas de plataforma restaura la sesión con `/platform/auth/refresh` al
cargar, igual que la de la clínica con la suya. El alta de clínica es un diálogo desde la lista, no una ruta.

### D6. Módulo `modules/platform`

Siguiendo `docs/frontend.md` §1/§4.1: screens de una línea en `screens/platform/`, la lógica en `modules/platform`
(componentes, hooks de React Query sobre el cliente orval, schemas Zod). Los genéricos que falten (p. ej. una tabla con
buscador si no existe ya) van a `core`. Las validaciones replican los DTO del backend (paridad, `coding-style.md` §7):

Reglas tal como quedan **después** de la task 1.9 (el `@Size(max = 254)` del correo todavía no está en el DTO; el
contrato OpenAPI se regenera tras ese cambio):

| Formulario | Reglas |
|---|---|
| Pago | `planCode` obligatorio ≤ 30 · `amount` > 0, hasta 8 enteros y 2 decimales · `months` 1–24 · `transferredOn` obligatoria, no futura · `operationNumber` obligatorio ≤ 60 · `requestId` obligatorio |
| Cortesía | `days` 1–365 · `reason` obligatorio, no en blanco, ≤ 500 · `requestId` obligatorio |
| Anulación | `reason` obligatorio, no en blanco, ≤ 500 |
| Precio | `listPrice` > 0, hasta 8 enteros y 2 decimales |
| Alta | `organizationName` obligatorio 2–120 · `adminEmail` obligatorio, válido, ≤ 254 |

**Correo ≤ 254:** `PlatformOrganizationRequest` hoy no lo limita y la columna `invitations.email` sí; un correo válido
más largo terminaría en error de base. Se agrega `@Size(max = 254)` al DTO, y el contrato lo hereda.

**Fecha "no futura":** se calcula con la fecha de **America/Lima**, no la del navegador, y es solo una validación previa:
la autoridad sigue siendo el backend (su `400` se muestra en el campo). Test alrededor del cambio de día en Lima.

### D7. Idempotencia en la consola

El formulario genera `requestId` (`crypto.randomUUID()`) al abrirse y lo conserva mientras no haya un registro exitoso.
Un reintento tras un fallo de red reenvía el mismo; tras un éxito, el formulario se cierra y el próximo se abre con uno
nuevo. Si el usuario cambia los datos después de un fallo, se genera uno nuevo (la API rechazaría el mismo id con otros
datos: `409 subscription-request-reused`).

### D8. Pago: sin vista previa, con eco del resultado

Decisión del user: la confirmación repite clínica, `slug`, monto, meses y número de operación, y las fechas se muestran
con la respuesta (`coversFrom`/`coversUntil`). Ninguna regla de "desde cuándo cubre" vive en el front. El monto se
precarga con precio de lista × meses cuando el plan tiene precio, y es editable (lo cobrado puede diferir del precio de
lista). El plan se elige entre los que se ofrecen; si hay uno solo, va preseleccionado.

### D10. Tiempo de respuesta del login de plataforma

Hoy una cuenta inexistente o que no es de plataforma sale antes de BCrypt, y una de plataforma con clave mal pasa por
BCrypt: la diferencia de tiempo delata qué correos son administradores de plataforma. El login de plataforma compara
contra un hash señuelo en esos casos: aproxima el costo de BCrypt y reduce el canal temporal, sin igualarlo del todo
(una clave mal de una cuenta válida además registra el intento fallido en la base). El login de la clínica queda como está
(fuera de alcance).

### D9. Diseño de las pantallas

Regla del proyecto (`docs/frontend.md` §4): `frontend-design` antes de codear las pantallas nuevas, con la dirección
aprobada por el user, y auditoría `impeccable` a 375 y 1280 px, claro y oscuro, antes del PR. Pensada primero para
escritorio; en 375 px la lista pasa a filas apiladas.

## Risks / Trade-offs

- [Cookie de plataforma robada sirve hasta 8 h] → `HttpOnly` + `Secure` + vencimiento absoluto; logout la revoca.
- [Un PLATFORM_ADMIN dado de baja sigue con acceso hasta 15 min] → aceptado: es el TTL del token de acceso; la
  renovación ya lo corta.
- [El interceptor elige sesión por prefijo de URL; una ruta mal nombrada usaría el token equivocado] → todos los
  endpoints de plataforma están bajo `/platform/` (los controladores lo fijan); test del interceptor para ambos prefijos.
- [Pago en la clínica equivocada] → el pago solo existe dentro del detalle, la confirmación repite nombre y `slug`, y
  un error se corrige anulando (flujo ya previsto).
- [Una sesión de clínica abierta en otra pestaña se cierra por error] → cada `clear` toca solo su store; test de
  convivencia.
- [Cambiar la clave desde la clínica cierra la consola] → aceptado y explícito (D1): es la regla vigente de cerrar
  todas las demás sesiones.

## Migration Plan

1. Migración `refresh_tokens.kind` con default `CLINIC`: compatible hacia atrás, las sesiones de clínica abiertas siguen.
2. Deploy normal (`dev` → `main`). Rollback: revertir el front basta para volver a operar por script; la columna nueva
   no estorba al backend anterior.
3. Tras el deploy: entrar a `/platform/login` en producción, registrar algo inocuo (p. ej. revisar la lista y los
   precios) y recién después dejar de usar los scripts.

## Open Questions

Ninguna que cambie specs o tareas.
