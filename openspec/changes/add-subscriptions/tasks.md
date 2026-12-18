# Tasks

## 1. Base de datos

- [ ] 1.1 `V37__subscriptions.sql` (design.md D1, D6): columna `trial_ends_on`, las cuatro tablas con sus `CHECK`, FK, índices, semilla `BASIC`, RLS forzada en las dos tablas de periodos, RLS sin forzar en `subscription_plan`, recorte de permisos (periodos, catálogo y `UPDATE` por columnas en `organizations`) y trigger `55000`. Clasificar las cuatro tablas en `TenantTableClassification` (dos por organización, dos sin organización) con su motivo. Verifica: `TenantTableInventoryIT` y `MigrationsAsNonSuperuserOwnerIT` en verde
- [ ] 1.2 IT de migración desde V36: una organización creada antes recibe la fecha de la migración + 29, y una insertada después sin indicar la columna, hoy en Lima + 29 ("Clínicas anteriores", "Prueba gratis"). Las fechas se comparan en `America/Lima`, nunca con `current_date`
- [ ] 1.3 IT de base como rol de aplicación: lectura e inserción con contexto de clínica A, de clínica B, de plataforma, sin contexto y de plataforma con organización; `CHECK` por tipo de periodo; `request_id` repetido; segunda anulación; `UPDATE` y `DELETE` rechazados también para el dueño; del catálogo solo la plataforma puede actualizar `list_price`, y nadie insertar, borrar ni tocar módulos; `trial_ends_on` no se puede actualizar, `name` y `status` sí, y `SELECT ... FOR UPDATE` sobre `organizations` funciona; una conexión reutilizada con las variables en cadena vacía no falla ("Solo la plataforma administra", "Los periodos son inmutables")

## 2. Backend: estado y periodos

- [ ] 2.1 Entidades, repositorios y `SubscriptionPolicy` (D2, D3), función pura. `Organization.trialEndsOn` con `@Generated` y `insertable = false, updatable = false` (D1): IT del alta por la plataforma que lo lee ya calculado, y de un guardado posterior que no lo cambia. Dominio `subscription` sin dependencias en `ServiceDomainBoundariesTest.ALLOWED`; si la regla de ArchUnit exige `@TenantId`, declarar la excepción con su ADR. Tests unitarios de "Estado de la suscripción" y "Desde cuándo cubre", con reloj fijo en los bordes de medianoche de Lima, fin de mes y año bisiesto
- [ ] 2.2 Registrar pago y cortesía (D3). Un test por scenario de "Registrar un pago", "Días de cortesía" y "Un reintento no duplica"; la fecha de transferencia "de mañana" se rechaza a las 19:30 de Lima (ya mañana en UTC) con reloj fijo; y tres carreras con pool propio: dos pagos distintos, el mismo identificador en una clínica y en dos
- [ ] 2.3 Anular (D4). Un test por scenario, y la carrera de una anulación contra un pago nuevo: el resultado no deja huecos
- [ ] 2.4 Planes, precio de lista y `hasModule` (D8). Un test por scenario de "Planes y módulos" y "Precio de lista", con un plan de prueba que incluye `CLINICAL_IMAGES`

## 3. Backend: solo lectura

- [ ] 3.1 Interceptor con su lista de excepciones y error `/errors/subscription-read-only` (D5). IT por scenario de "Solo lectura por impago", "La lectura nunca se corta" y "La cuenta personal sigue operativa", incluido el token emitido antes del corte y la reactivación sin renovarlo
- [ ] 3.2 Prueba de cobertura: recorrer todas las rutas registradas y exigir que cada escritura esté bloqueada o en la lista de método y ruta exactos (D5), que la lista no tenga comodines ni entradas sin ruta real, y que todo `GET` use servicios de solo lectura. Verifica: la prueba falla con un controlador de prueba que agrega una escritura, también bajo `/auth` y `/me`. IT de login, refresh y logout con el token de una clínica en solo lectura en la cabecera
- [ ] 3.3 Comprobar que el alta de una clínica y los tests existentes no cambian. Verifica: `mvn verify` en verde, también con `-Duser.timezone=Pacific/Kiritimati`

## 4. Backend: API

- [ ] 4.1 Endpoints de plataforma (D7) con la lista ordenada por vencimiento. Un test por scenario de "La plataforma consulta" y "Solo la plataforma administra": `401` sin sesión, `403` para `ADMIN` y `MEMBER`, y el conjunto exacto de campos del JSON
- [ ] 4.2 Endpoints de la clínica: el común no trae fechas ni montos; el detalle responde `403` a un `MEMBER`
- [ ] 4.3 Regenerar `contracts/openapi.json` (solo agrega; `operationId` únicos, errores RFC 9457) y documentar el `403` de solo lectura en las escrituras. Verifica: `frontend-codegen-drift` en verde

## 5. Frontend

- [ ] 5.1 Regenerar el cliente orval; módulo `subscriptions` en `ALLOWED` de `eslint.config.js` y hooks de React Query. Verifica: `eslint.boundaries.test.ts` en verde
- [ ] 5.2 `SubscriptionBanner` en `AppLayout` y `MutationCache.onError` en el `QueryClient` (D9), armado en una función que usan `main.tsx` y la prueba. Un test por scenario de "Aviso de vencimiento y de solo lectura", más: una mutación con su propio `onError` también dispara el aviso, no aparece si la consulta falla y no se imprime
- [ ] 5.3 Pantalla "Suscripción", con su sección y su ruta solo para `ADMIN`. Un test por scenario de "Pantalla de suscripción", además de carga y error
- [ ] 5.4 e2e: la pantalla y el aviso caben a 375, 768 y 1280 px sin desplazamiento horizontal

## 6. Operación y documentación

- [ ] 6.1 `scripts/clinic-subscription.ps1` (D10). Verifica: en local, listar, registrar un pago, dar cortesía, anular y fijar el precio, con tildes correctas en el motivo
- [ ] 6.2 `docs/deployment.md` §11: cobrar a una clínica paso a paso, qué hacer ante un pago mal registrado y las consultas de verificación de Neon
- [ ] 6.3 `docs/backend.md` §8.1: el recorte de permisos y las dos tablas como excepción a "sin `missing_ok`" y a `@TenantId`, con enlace a `ADR-0024`, y la regla de solo lectura para endpoints nuevos. `docs/domain.md`: plan, periodo, estados y su diagrama. `ADR-0024` a Implementado

## 7. Cierre

- [ ] 7.1 `mvn verify`, `pnpm validate` y `openspec validate add-subscriptions --strict` en verde
- [ ] 7.2 Prueba manual con datos falsos: una clínica en prueba, en aviso, en gracia y en solo lectura (moviendo `trial_ends_on` en la base local), como `ADMIN` y como `MEMBER`, en PC y celular; pagar con el script y comprobar que vuelve a escribir sin iniciar sesión otra vez

## Workflow follow-up

- Revisión de Codex del propose (prompt en el chat) y PR a `dev`.
- Tras el release: verificar en Neon `trial_ends_on`, RLS, permisos y triggers; fijar el precio del plan Básico; dar cortesía a la clínica propia.
- Change siguiente: pantalla de plataforma, suspender y cerrar una clínica, y mensaje de login correcto para una clínica suspendida.
- Al archivar: sincronizar `subscriptions` y marcarla como construida en `docs/vision.md`.
