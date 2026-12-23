# Tasks: add-platform-console

## 1. Backend: sesión renovable de plataforma

- [ ] 1.1 Migración nueva (siguiente versión libre): `refresh_tokens.kind` `VARCHAR NOT NULL DEFAULT 'CLINIC'` con `CHECK (kind IN ('CLINIC','PLATFORM'))`, y la tabla sigue clasificada en el inventario de `multi-tenancy`. Verifica: IT de migración (columna, default en filas existentes, `CHECK` rechaza otro valor) e IT del inventario en verde (D1)
- [ ] 1.2 Entidad/repositorio: `findByTokenHashAndKind`, `deleteByTokenHashAndKind` y el consumo atómico de la rotación filtrado por tipo; `AuthService` usa `CLINIC` en refresh **y logout**; vencimiento con `!expiresAt.isAfter(now)` (D1). Verifica: los tests existentes de `AuthService` (refresh, logout, cambio y recuperación de contraseña) siguen en verde, más un test del borde exacto de vencimiento en la clínica
- [ ] 1.3 `PlatformAuthService.login` crea token `PLATFORM` con `expires_at = ahora + platform-session-ttl` (`PT8H`, propiedad nueva `PLATFORM_SESSION_TTL`) y `PlatformAuthController` pone la cookie `platform_refresh_token` (`Path=<context>/platform/auth`, `HttpOnly`, `Secure`, `SameSite=Lax`) vía `RefreshCookieFactory`. Verifica: test de slice "Login de plataforma emite la cookie de refresco" y "Login de plataforma rechazado" sin cookie (D2, D3)
- [ ] 1.4 `POST /platform/auth/refresh`: rota heredando `expires_at`, comprueba identidad `ACTIVE` y en `platform_admins`, rechaza vencido/revocado/ya usado y borra la cookie al rechazar. Verifica: un test por scenario de "Renovación de la sesión de plataforma" (incluido "Token que vence en ese mismo instante") y "La renovación no alarga la sesión" (con `Clock` fijo)
- [ ] 1.5 `POST /platform/auth/logout`: revoca y borra la cookie de plataforma sin tocar la de clínica. Verifica: tests de "Logout de plataforma" y "La sesión de clínica sigue abierta"
- [ ] 1.6 Separación de tipos: el refresh de clínica rechaza un token `PLATFORM` y el de plataforma rechaza uno `CLINIC`; las dos sesiones conviven. Verifica: IT con los cinco scenarios de "Sesiones de clínica y de plataforma separadas" (incluidos los dos logout con el token del otro tipo), y un test HTTP que compruebe a la vez `refresh_token; Path=/api/auth` y `platform_refresh_token; Path=/api/platform/auth` en creación, rotación y borrado, y que el logout de una no borra la otra
- [ ] 1.7 Cambio de contraseña desde la clínica cierra también las sesiones de plataforma de la misma identidad (D1). Verifica: IT de "Cambio de contraseña con la consola abierta" con un token de cada tipo
- [ ] 1.8 Login de plataforma con hash señuelo cuando la cuenta no existe, no está activa o no es de plataforma (D10). Verifica: test de que el señuelo se evalúa en esos rechazos (encoder espiado), sin cambiar la respuesta `401`
- [ ] 1.9 `@Size(max = 254)` en `PlatformOrganizationRequest.adminEmail` (D6). Verifica: test de slice con un correo válido de 255 caracteres que responde `400` sin tocar la base
- [ ] 1.10 Seguridad y contrato: `/platform/auth/refresh` y `/logout` públicos como el login; anotaciones OpenAPI (respuestas 200/401); `contracts/openapi.json` regenerado. Verifica: test de contrato en verde y `mvn verify` completo en UTC

## 2. Frontend: sesión y rutas de plataforma

- [ ] 2.1 Regenerar el cliente orval (refresh/logout de plataforma). Verifica: `pnpm typecheck` en verde y el diff solo toca `generated/`
- [ ] 2.2 `usePlatformSessionStore` (en memoria) y el interceptor de `httpClient` que elige token y refresco por prefijo `/platform/`, con single-flight propio y redirección a `/platform/login?expired=1` al fallar; la sesión se elige parseando el pathname, y login/register/refresh/logout de ambas sesiones no disparan refresco (D4). Verifica: tests de `httpClient` para ambos prefijos, refresco de plataforma, fallo que limpia solo plataforma, y un `401` en cada logout que no refresca
- [ ] 2.3 Rutas `/platform/*`, guarda que restaura con `/platform/auth/refresh`, `PlatformLayout` sin branding ni avisos de clínica (D5). Verifica: Vitest de "Sin sesión de plataforma", "Con sesión de clínica pero sin la de plataforma", "Recarga con sesión de plataforma vigente"
- [ ] 2.4 Dirección visual con `frontend-design` para login, lista, detalle, precios y diálogos, anclada en `docs/frontend.md` §4 y `DESIGN.md`. Verifica: el user aprueba la dirección antes de codear las pantallas (D9)

## 3. Frontend: pantallas de la consola

- [ ] 3.1 Login de plataforma (`modules/platform`, schema Zod, mensaje único de rechazo, aviso de sesión vencida) y cerrar sesión. Verifica: Vitest/MSW de los cuatro scenarios de "Login de la consola" y "El login de la clínica no muestra la consola"
- [ ] 3.2 Lista de clínicas con orden por vencimiento, buscador, vacío y error. Verifica: Vitest/MSW de los cuatro scenarios de "Lista de clínicas"
- [ ] 3.3 Detalle de clínica con periodos y anulados marcados; "no se encontró". Verifica: Vitest/MSW de "Historial completo" y "Clínica que no existe"
- [ ] 3.4 Registrar pago: schema Zod con paridad del DTO, monto precargado, confirmación con eco, fechas cubiertas al terminar, errores de API por campo (D6, D8); fecha "no futura" con la de America/Lima. Verifica: Vitest/MSW de los cuatro scenarios de "Registrar un pago desde el detalle" y un test con el reloj en el cambio de día de Lima
- [ ] 3.5 `requestId` por intento, reutilizado al reintentar y nuevo tras éxito o cambio de datos (D7). Verifica: Vitest/MSW de los cuatro scenarios de "Un reintento desde la consola no duplica el registro", incluido el `409 subscription-request-reused`
- [ ] 3.6 Cortesía con confirmación y fechas al terminar. Verifica: Vitest/MSW de los tres scenarios de "Dar días de cortesía"
- [ ] 3.7 Anular solo el último vigente, motivo obligatorio, aviso de que deja de cubrir, manejo de `409 subscription-period-not-last`. Verifica: Vitest/MSW de los tres scenarios de "Anular el último periodo vigente"
- [ ] 3.8 Precios: lista de planes y cambio de precio con confirmación. Verifica: Vitest/MSW de los tres scenarios de "Precios de los planes"
- [ ] 3.9 Alta de clínica (diálogo desde la lista) con invitación y vencimiento al terminar. Verifica: Vitest/MSW de los tres scenarios de "Alta de clínica desde la consola"
- [ ] 3.10 e2e Playwright: login de plataforma → lista → detalle → registrar pago → ver fechas, y convivencia con una sesión de clínica abierta. Verifica: e2e en verde
- [ ] 3.11 Auditoría `impeccable` a 375 y 1280 px, claro y oscuro, de todas las pantallas de la consola; aplicar solo los hallazgos que apruebe el user. Verifica: informe de la auditoría y re-captura tras los arreglos

## 4. Docs y verificación

- [ ] 4.1 `docs/deployment.md` §11: operar desde la consola (URL, sesión de 8 h), los scripts como respaldo, y `PLATFORM_SESSION_TTL` en las variables. Verifica: la sección describe el flujo de cobro desde la consola
- [ ] 4.2 `docs/domain.md` si cambia el modelo (tipo de sesión en `refresh_tokens`). Verifica: el ER o el glosario lo menciona
- [ ] 4.3 Gates: `mvn verify` en UTC, `pnpm validate`, e2e y `openspec validate add-platform-console --strict`. Verifica: todo en verde antes del PR
- [ ] 4.4 Prueba manual en local en la rama del change: login, lista, pago, cortesía, anular, precio, alta, cerrar sesión, y que la sesión de clínica sigue abierta en otra pestaña. Verifica: el user confirma la prueba

## Workflow follow-up

- Al archivar: marcar `platform-console` como construida en `docs/vision.md` y enlazar su spec.
- Tras el release: entrar a `/platform/login` en producción y operar el siguiente cobro desde la consola.
- Change posterior: suspender y cerrar clínicas (explore propio); otro para retirar los scripts.
