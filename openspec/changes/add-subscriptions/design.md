# Design

## Context

Motivación y alcance: ver `proposal.md`. Lo construido que condiciona el diseño:

- **Plataforma** (`add-platform-admin`): `/platform/**` exige `PLATFORM_ADMIN`, cuyo token **no lleva organización**. Hoy
  solo hay login y alta de clínicas, operados con `scripts/new-clinic.ps1`.
- **RLS** (`docs/backend.md` §8.1, `ADR-0022`): la política habitual exige `app.organization_id` y falla sin contexto.
  Toda tabla nueva se clasifica en `TenantTableClassification`.
- **En Neon el dueño de las tablas no es superusuario**: la RLS forzada también rige para Flyway.
- **Sin `@Scheduled` ni `@Async`** (los prohíbe ArchUnit), y el backend de producción duerme.
- **La vigencia de la colegiatura** ya se calcula por fecha en `America/Lima` (`ClinicalCapacityService`).
- **Solo inserción** (V34, V36): `REVOKE UPDATE, DELETE` más trigger `55000`.
- Hay 43 lugares en los tests que insertan organizaciones por SQL: lo que necesite una clínica para poder escribir tiene
  que nacer con ella.

## Goals / Non-Goals

**Goals:**
- Que olvidar el control en un endpoint nuevo no abra un hueco: se bloquea por defecto.
- Que el estado sea una función de los datos y la fecha, sin nada que sincronizar.
- Que un error de la aplicación en el contexto de una clínica no pueda alargarle la suscripción: la base lo rechaza. No
  protege de quien tenga la credencial del rol de la aplicación, que puede fijar cualquier identidad, igual que hoy.

**Non-Goals:**
- Modelar facturación: no hay factura, deuda ni saldo, solo periodos cubiertos.
- Diseñar los cupos o el bloqueo de módulos que no existen.

## Decisions

### D1. Modelo: la prueba en la organización y un libro de periodos

`V37__subscriptions.sql`:

| Objeto | Contenido |
|---|---|
| `organizations.trial_ends_on` | `DATE NOT NULL DEFAULT ((now() AT TIME ZONE 'America/Lima')::date + 29)` |
| `subscription_plan` | `code VARCHAR(30)` PK, `name`, `list_price NUMERIC(10,2) NULL CHECK (list_price > 0)`, `active`. Semilla: `BASIC`, "Básico", sin precio |
| `subscription_plan_module` | `plan_code` → plan, `module CHECK (module IN ('CLINICAL_IMAGES','ELECTRONIC_RECEIPTS'))`, PK compuesta. Sin filas |
| `subscription_period` | `organization_id`, `kind` (`PAYMENT`, `COURTESY`), `plan_code NULL`, `covers_from DATE`, `covers_until DATE CHECK (covers_until >= covers_from)`, `amount`, `months`, `transferred_on`, `operation_number`, `reason`, `request_id UUID UNIQUE`, `registered_at`, `registered_by_user_id` → `users` |
| `subscription_period_annulment` | `organization_id`, `period_id UNIQUE`, `reason`, `annulled_at`, `annulled_by_user_id` → `users` |

- Un `CHECK` por tipo: `PAYMENT` exige plan, monto > 0, meses 1–24, fecha y número de operación, sin motivo; `COURTESY`
  exige motivo y no admite monto, meses, fecha ni operación. Textos sin blancos (`btrim`).
- FK compuesta `(organization_id, period_id)` en la anulación, sin `ON DELETE CASCADE`. Índice por
  `(organization_id, covers_until)`.
- Solo inserción en las dos últimas: `REVOKE` y trigger propio.
- **Los permisos por defecto de V6 dan `INSERT`, `UPDATE` y `DELETE` sobre toda tabla: se recortan aquí.**
  - `subscription_plan`: `REVOKE INSERT, UPDATE, DELETE` y `GRANT UPDATE (list_price)`. Además, RLS habilitada **sin
    forzar**: `SELECT` para todos y `UPDATE` solo con la condición de plataforma de D6. Sin forzar, el dueño puede cambiar
    el catálogo en migraciones futuras también en Neon. La entidad mapea las demás columnas con `updatable = false`.
  - `subscription_plan_module`: `REVOKE INSERT, UPDATE, DELETE`. El catálogo cambia por migración, junto con el módulo que
    lo justifica.
  - `organizations`: `REVOKE UPDATE` y `GRANT UPDATE (name, type, status, updated_at)`, lo que la entidad puede
    actualizar. Sin esto, el rol de la aplicación podría mover `trial_ends_on`, porque la tabla no tiene RLS. El bloqueo
    de D3 sigue funcionando: `SELECT ... FOR UPDATE` pide `UPDATE` en al menos una columna.
- **`ALTER TABLE ... ADD COLUMN` con ese `DEFAULT` rellena a las clínicas existentes** con la fecha de la migración + 29:
  cumple "Clínicas anteriores" sin un `UPDATE`. Las nuevas reciben el mismo valor por defecto: en
  `Organization` va con `@Generated` (al insertar) y `@Column(insertable = false, updatable = false)`, así que Hibernate no
  la escribe, la lee tras el alta y el código del alta no cambia.

**Descartado: una fila de suscripción por clínica** con su estado. Habría que crearla en cada alta y en cada test, y
decidir qué pasa si falta; con la columna ese caso no existe.
**Descartado: guardar la prueba como un periodo más.** Necesitaría un autor que no existe al migrar.

### D2. El estado se deriva de una sola fecha

`SubscriptionPolicy` es una función pura sobre `trial_ends_on`, los periodos sin anular y "hoy" en `America/Lima` (del
`Clock` inyectado):

```
ultimo = max(trial_ends_on, covers_until de los periodos sin anular)
hoy <= trial_ends_on   -> TRIAL
hoy <= ultimo          -> ACTIVE
hoy <= ultimo + 7      -> GRACE
si no                  -> READ_ONLY
```

Un máximo basta porque no puede haber huecos dentro de la cobertura: cada periodo empieza donde termina el anterior o, en
solo lectura, hoy (D3), y solo se anula el último (D4). La gracia es una constante, no configuración.

El mismo "hoy" (un solo método, con el `Clock` inyectado) sirve para el estado, para `covers_from` y para rechazar una
fecha de transferencia futura. No se usa `@PastOrPresent`, que toma la zona del servidor: en producción es UTC y desde las
19:00 de Lima aceptaría la fecha de mañana.

La zona es siempre la de Perú, no `OrganizationSettings.timezone`: el plazo es del contrato con Dentdesk, no de la agenda
de la clínica.

**Descartado: una tarea diaria que cambie `Organization.status`.** El servidor duerme, ArchUnit lo impide y un fallo de
la tarea dejaría estados viejos.

### D3. Registrar un periodo

En una transacción, con `PESSIMISTIC_WRITE` sobre la fila de la organización (`404` si no existe):
1. Busca `request_id`: mismos datos y clínica → `200` con el periodo existente; otros → `409`
   `/errors/subscription-request-reused`.
2. `covers_from` = `ultimo + 1`, o hoy si está en `READ_ONLY`.
3. Pago: `covers_until = covers_from.plusMonths(meses).minusDays(1)`. Cortesía: `covers_from + días - 1`.
4. El plan de la cortesía es el del último periodo sin anular, o `NULL` si no hay ninguno: prolonga la prueba, con todos
   los módulos.

El bloqueo serializa registros y anulaciones de una clínica: dos pagos a la vez quedan consecutivos. El `UNIQUE` cubre el
mismo identificador en dos clínicas a la vez (`23505` → `409`).

En solo lectura cuenta el día del **registro** y no el de la transferencia: entre uno y otro la clínica siguió bloqueada,
y no debe pagar por nuestra demora. `transferred_on` se guarda solo como constancia.

`plusMonths` recorta los fines de mes (31 de enero + 1 mes llega al 27 de febrero). Se acepta: como mucho mueve la
fecha unos días y la cortesía lo corrige.

### D4. Anular solo el último

Mismo bloqueo. Se rechaza con `409` si hay un periodo posterior sin anular o si ya estaba anulado. Anular uno intermedio
abriría un hueco y obligaría a recalcular los siguientes; corregir uno viejo es anular hacia atrás y volver a registrar.

### D5. Solo lectura: un interceptor que bloquea por defecto

Un `HandlerInterceptor` sobre todas las rutas:

```
metodo GET / HEAD / OPTIONS          -> pasa
sin OrganizationContext               -> pasa (/platform/**, peticiones sin token)
metodo y ruta en las excepciones      -> pasa
estado READ_ONLY                      -> 403 /errors/subscription-read-only
```

- **Excepciones por método y ruta exactos**, en un solo lugar y sin comodines, para que una escritura nueva bajo `/auth`
  o `/me` nazca bloqueada (mismo criterio que `PublicPaths`):
  - `POST` de `/auth/login`, `/auth/register`, `/auth/refresh`, `/auth/logout`, `/auth/invitations/validate`,
    `/auth/invitations/verify`, `/auth/password-recovery`, `/auth/password-reset`, `/auth/password-reset/check`;
  - `POST /auth/password`, `PATCH /me/profile` y `PUT /me/professional-credential`: datos de la persona, no de la clínica.

  Las rutas públicas también van en la lista: el cliente manda el token en todas las peticiones si lo tiene y
  `JwtAuthenticationFilter` fija la organización, así que no basta con confiar en que "no tienen contexto".
- Interceptor y no filtro: corre después de la autenticación (`401` sigue ganando) y su excepción la convierte
  `GlobalExceptionHandler` en RFC 9457. El `403` por solo lectura gana al de rol, que es lo que el usuario necesita saber.
- `403` con `type` propio. `402 Payment Required` está reservado y los intermediarios lo tratan de forma desigual.
- **Se consulta la base en cada escritura**, sin caché ni claim en el token: así el corte y la reactivación son
  inmediatos. Es una consulta por índice; las lecturas no la pagan.
- **Una prueba recorre todas las rutas registradas** y exige que cada método de escritura esté bloqueado o en la lista, y
  que ningún `GET` escriba: los servicios que responden un `GET` deben ser de solo lectura. Si alguno no lo es, se decide
  ahí.

**Descartado: `@PreAuthorize` o una anotación por método.** Son más de 50 endpoints y el próximo se olvidaría.
**Descartado: bloquear en la base** (políticas por estado en cada tabla). Toca todas las tablas de negocio para proteger
de un riesgo que es de cobro, no de privacidad.

### D6. Acceso de la plataforma con RLS forzada

Las dos tablas con `organization_id` llevan RLS forzada y van en la lista 1. Sus políticas difieren de las habituales:

| Operación | Quién |
|---|---|
| `SELECT` | la clínica del contexto, **o** un administrador de plataforma sin organización en el contexto |
| `INSERT` | solo un administrador de plataforma sin organización en el contexto |

Las dos variables se leen como `NULLIF(current_setting('app.…', true), '')`: al terminar una transacción, la variable local
queda en cadena vacía en la conexión del pool y sin el `NULLIF` el `::BIGINT` fallaría (precedente: V28).

"Administrador de plataforma" se comprueba en la propia política: existe en `platform_admins` el `app.user_id` de la
transacción, que sale del token verificado. Exigir que no haya organización impide que una sesión de clínica vea otras
aunque la identidad también sea de plataforma.

Estas políticas leen `app.organization_id` con `missing_ok`, al revés que la regla de §8.1, porque para la plataforma la
ausencia es lo normal. Quien no es ni una cosa ni la otra ve cero filas en vez de un error. El control de D5 siempre corre
con organización en el contexto, y `trial_ends_on` no depende de estas políticas.

Las entidades no llevan `@TenantId`: con el centinela `0` la plataforma no vería nada. Los repositorios reciben siempre el
`organizationId`, que en los endpoints de la clínica sale de `OrganizationContext` y en los de plataforma, de la ruta ya
autorizada. El motivo y sus límites quedan en [`ADR-0024`](../../../docs/adr/0024-impago-solo-lectura.md).

**Descartado: fijar como contexto la clínica de la ruta.** Daría a la plataforma acceso a toda tabla clínica de esa
clínica; hoy no tiene ninguno y así debe seguir.
**Descartado: excepción sin RLS** (lista 3). Un olvido en una consulta mostraría pagos de otras clínicas.

### D7. API

| Método y ruta | Quién | Qué |
|---|---|---|
| `GET /platform/organizations` | plataforma | clínicas con estado, plan y último día, por vencimiento |
| `GET /platform/organizations/{id}/subscription` | plataforma | detalle y periodos |
| `POST /platform/organizations/{id}/subscription/payments` | plataforma | registrar pago |
| `POST /platform/organizations/{id}/subscription/courtesies` | plataforma | otorgar días |
| `POST /platform/organizations/{id}/subscription/periods/{periodId}/annulment` | plataforma | anular |
| `GET /platform/plans` · `PUT /platform/plans/{code}/list-price` | plataforma | catálogo y precio |
| `GET /organizations/me/subscription` | cualquier miembro | `readOnly` y módulos, nada más |
| `GET /organizations/me/subscription/detail` | `ADMIN` | estado, fechas, días restantes, plan, periodos |

Dos recursos para la clínica, y no uno con campos que aparecen según el rol: así el contrato dice la verdad y un `MEMBER`
no recibe fechas ni montos. El servidor entrega los días restantes y la fecha de solo lectura; el front no calcula plazos.

Dominio `service.subscription`, sin dependencias de otros dominios. `platform` no cambia las suyas: los controladores de
plataforma llaman a `service.subscription`, que comprueba de nuevo que la identidad sea de plataforma, como `provision`.

### D8. Módulos

`SubscriptionService.hasModule(organizationId, module)`: en prueba, siempre sí; si no, según el plan del periodo que cubre
hoy, o del último si está en gracia o solo lectura; con plan `NULL` (cortesía sobre la prueba), sí.

Los dos valores del enum son los que el negocio ya nombró. Hoy su único consumidor es la respuesta a la clínica; el
primer módulo extra agrega su plan por migración, su propio control y sus cupos.

### D9. Frontend

Módulo `subscriptions`, sin dependencias de otros módulos:
- **`SubscriptionBanner`** en `AppLayout`, sobre el contenido y oculto al imprimir. Solo lectura usa el recurso común; el
  aviso previo, el detalle, que se pide solo si el rol es `ADMIN`. Si la consulta falla, no se muestra nada: el control
  es del servidor.
- **Pantalla "Suscripción"** en `sections.ts` y `navItems.ts`, solo `ADMIN`. Para pagar, enlaza al contacto de
  `supportContact`: no publica datos bancarios en el repo.
- Ante un error `/errors/subscription-read-only`, `MutationCache.onError` del `QueryClient` (hoy sin configurar, en
  `main.tsx`) invalida la consulta de la suscripción y el aviso aparece solo. Va en la caché de **mutaciones** porque solo
  las escrituras reciben ese error, y corre aunque la mutación tenga su propio `onError`. El mensaje lo muestra cada formulario con el `detail` del servidor.
- Los botones no se deshabilitan uno por uno: serían decenas de condiciones en todos los módulos para una regla que el
  servidor ya aplica.

### D10. Operación por script

`scripts/clinic-subscription.ps1` con las acciones `List`, `Show`, `Payment`, `Courtesy`, `Annul` y `Price`. Reutiliza el
patrón de `new-clinic.ps1` (clave por teclado, UTF-8, TLS 1.2, errores RFC 9457). Las que escriben muestran la clínica y
las fechas actuales y piden confirmación; el `request_id` se genera una vez y se reutiliza si se reintenta.

## Risks / Trade-offs

- **[Un error deja a una clínica que pagó en solo lectura]** → la lectura nunca se corta; el script corrige en un minuto
  y una cortesía compensa. Todas las clínicas arrancan con 30 días por delante del despliegue.
- **[Una nota a medio escribir queda sin firmar al terminar la gracia]** → el `ADMIN` ve el aviso al menos 14 días antes;
  el borrador se conserva y se firma al reactivarse.
- **[Un usuario llena un formulario y recién al guardar ve el rechazo]** → el aviso fijo lo anticipa. Si molesta en la
  práctica, se deshabilitan las entradas principales en otro change.
- **[La política con rama de plataforma es nueva y más compleja]** → pruebas de motor con cuatro contextos: clínica A,
  clínica B, plataforma y ninguno; y la identidad de plataforma con una organización en el contexto.
- **[Limitar la escritura puede chocar con el contrato o con la ley]** → se mantiene la lectura, pero nada de esto está
  verificado contra un texto oficial: lo confirma el abogado antes del primer cliente real (`ADR-0024`).
- **[El bloqueo del pago de pacientes impide registrar dinero que la clínica sí recibió]** → es parte de lo decidido:
  puede registrarlo al reactivarse, con la fecha de ese día.

## Migration Plan

1. Antes del release, avisar que las clínicas existentes tendrán 30 días desde ese momento. Hoy solo hay datos falsos.
2. `V37` agrega una columna y tablas nuevas; las políticas se crean con las tablas vacías, así que el dueño no superusuario
   de Neon la aplica igual.
3. Tras el release: verificar en Neon `trial_ends_on`, RLS forzada, permisos y triggers; fijar el precio del plan Básico.
4. **Volver atrás**: la versión anterior funciona con la base migrada, porque la columna tiene valor por defecto. No se
   revierte la migración.

## Open Questions

- Precio del plan Básico: lo fija el administrador de plataforma con el script; no cambia el diseño.
