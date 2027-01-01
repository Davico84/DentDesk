# Dominio de negocio — OdontoRisas

Dimensión de **negocio** (sustituible por proyecto). Base de conocimiento del dominio de la clínica dental: actores, glosario y modelo conceptual. Documento **vivo**: crece y se detalla a medida que cada capacidad se especifica y construye.

- Complementa `docs/vision.md` (objetivos + roadmap), `docs/architecture.md` (capas) y `docs/backend.md` (JPA/persistencia).
- Aquí va el **modelo conceptual** (entidades, relaciones, reglas de negocio de alto nivel). El **esquema físico** lo define Flyway (`modules/backend/.../db/migration`), no este documento.

---

## Actores del negocio

| Actor | Descripción | Rol |
|---|---|---|
| **Administrador** | El dueño o gerente. Gestiona **el personal**, la facturación, el inventario y las métricas. En la clínica pequeña **suele ser también el odontólogo**, por eso su rol lo abarca todo. | `ADMIN` |
| **Odontólogo / Dentista** | Personal **clínico**. Es el único que realiza el **acto clínico**: odontograma, diagnósticos, tratamientos, notas e imágenes. | `DENTIST` |
| **Recepcionista** | Personal **administrativo**. Agenda y reprograma citas, da de alta pacientes y cobra. **No realiza actos clínicos.** | `RECEPTIONIST` |
| **Paciente** | Persona atendida (menor o adulto). Es un **cliente de la clínica**: un registro clínico-administrativo, **no una identidad del sistema**. No tiene cuenta ni inicia sesión; lo da de alta el staff. | — (sin cuenta) |
| **Tutor / Responsable** | Adulto responsable de un paciente **menor**. No es necesariamente usuario del sistema; sus datos viven en el `Patient`. Otorga el consentimiento en menores. | — |

> **Actor ≠ rol.** El **actor** es *quién eres en la clínica* (existe aunque no haya software); el **rol** es *qué te deja hacer el sistema*. El mapeo **no es 1:1**:
> - Hay **actores sin rol**: el paciente y el tutor no entran al sistema.
> - Un **rol cubre varios actores**: `ADMIN` vale para el dueño y para un gerente.
> - Un **actor puede tener varios roles**, porque **el rol vive en la membresía, no en la persona**: Ana es `ADMIN` en su clínica y `DENTIST` en otra donde colabora los martes. El actor es global (*"soy odontóloga"*); el rol es **por clínica**. El modelo ya lo soporta.

**La frontera que de verdad importa: el acto clínico.**

| | Agenda · Pacientes · Cobros | Odontograma · Diagnóstico · Tratamientos | Personal · Inventario · Ajustes |
|---|:---:|:---:|:---:|
| `ADMIN` | ✅ | ✅ | ✅ |
| `DENTIST` | ✅ | ✅ | ❌ |
| `RECEPTIONIST` | ✅ | ❌ **nunca** | ❌ |

> Que un recepcionista **no pueda tocar el odontograma ni registrar un diagnóstico** no es un capricho de permisos: es un **acto clínico**, con responsabilidad profesional detrás. Es la razón de ser de este desglose.
>
> `ADMIN` puede todo —incluido lo clínico— porque **el dueño de una clínica pequeña normalmente es el odontólogo**. La contrapartida asumida: un gerente **no** clínico con rol `ADMIN` tendría acceso clínico. Si algún día hace falta separarlo (clínica grande con gerente administrativo), la evolución natural es desdoblar en *rol clínico* + *flag de administración*.

> 🔄 **Modelo revisado por [`ADR-0016`](adr/0016-responsabilidad-clinica.md) D7 (2026-08-03).** La capacidad clínica **deja de ser un rol** y pasa a ser una **credencial**: tener colegiatura COP registrada. El eje administrativo se reduce a **`ADMIN` | `MEMBER`**; `DENTIST` y `RECEPTIONIST` **desaparecen como roles**, porque la única diferencia entre ellos era quién atiende — y eso ahora lo dice la colegiatura. Un odontólogo dueño es `ADMIN` **con** colegiatura; un gerente administrativo es `ADMIN` **sin** ella, y no accede a lo clínico. La tabla de abajo describe los **actores** (que siguen siendo válidos), no el modelo de roles.

> ✅ **Estado (2026-10-27): los dos ejes están construidos.** El administrativo, **`ADMIN` | `MEMBER`** (`update-registration-organization-linking`): el `ADMIN` invita a su personal como `MEMBER`. El clínico, la **credencial profesional** (`update-staff-professional-credential`): el propio profesional declara su COP y hasta cuándo está habilitado, la habilitación vence sola y el `ADMIN` puede retirarla en su clínica. Hoy la credencial abre la **firma** de los actos clínicos (cerrar la admisión, sellar la nota); la **lectura** de lo clínico todavía no está restringida: un `MEMBER` sin credencial (p. ej. la recepcionista) aún ve el odontograma y las notas. Esa puerta es el change siguiente (`ADR-0016` D2–D3).

> **Fuera de la clínica: el administrador de plataforma.** El operador de Dentdesk (`PlatformAdmin`, ver *Entidades*) da de alta cada clínica y emite la invitación de su primer `ADMIN`. **No es un actor de la clínica** ni tiene membresía en ninguna: su autorización es global y no da acceso a datos clínicos.

## Glosario de términos clave

| Término | Significado |
|---|---|
| **Organización (tenant)** | Cliente del SaaS que se aísla del resto. En este producto, una **clínica** es una organización. |
| **Identidad** | La persona (`User`), única en toda la plataforma (correo único global). No tiene rol ni organización propios. |
| **Membresía** | Pertenencia de una identidad a una organización, con su **rol** en ella. Un usuario puede tener varias. |
| **Aislamiento (multi-tenant)** | Garantía de que una clínica **no ve ni modifica** los datos de otra, aunque compartan la instalación. Es la promesa central del SaaS. *(Cómo se implementa: `docs/backend.md §8.1`.)* |
| **Ficha dental** | Vista compuesta (pantalla) que centraliza la atención de un paciente: datos, odontograma, tratamientos, notas, pagos, imágenes e historial de citas. No es una entidad. |
| **Odontograma** | Representación del estado dental del paciente pieza por pieza y por superficie. |
| **Notación FDI (ISO 3950)** | Código de dos dígitos por pieza (permanentes 11–48; temporales 51–85). |
| **Dentición** | Conjunto de piezas: **temporal** (de leche), **permanente** (adulta) o **mixta** (transición en menores). Se deriva de la edad. |
| **Superficie dental** | Cara de una pieza: `M` mesial · `D` distal · `V` vestibular · `P`/`L` palatino/lingual · `O`/`I` oclusal/incisal. |
| **Cuadrante** | Cada una de las divisiones de la boca; primer dígito del código FDI. |
| **Anamnesis** | Antecedentes clínicos del paciente (alergias, condiciones, medicación) que condicionan el tratamiento. |
| **Nota de consulta** | Registro clínico de **cada atención posterior a la admisión** (la primera atención es la Historia Clínica + odontograma inicial). No es la cita: la cita es el turno agendado; la nota es lo que el odontólogo registró al atender. |
| **Asiento de antecedente** | Alta o baja de una alergia/RAM, antecedente patológico o medicación, registrada en una nota. La baja no borra el alta: lo vigente se calcula. |
| **Corrección de error material** | Registro **nuevo** que corrige un campo de texto de una nota sellada, con motivo, sin tocar el original (DS 009-2017-SA art. 47 c). No aplica a diagnósticos ni a omisiones. |
| **Suscripción** | Lo que la clínica paga por usar Dentdesk. No es lo que el paciente le paga a la clínica (eso es su *cuenta*). |
| **Periodo** | Tramo de días que cubre a una clínica: por un **pago** (con plan, monto y operación) o por una **cortesía** (días sin cobro, con motivo). |
| **Gracia** | Los 7 días siguientes al último día cubierto: todo sigue funcionando. |
| **Solo lectura** | Después de la gracia, la clínica consulta e imprime todo, pero no registra nada hasta renovar. |
| **Consentimiento informado** | Autorización del tratamiento; en menores lo otorga el tutor/responsable. |

---

## Fuente de verdad (local-first)

| Tipo de información | Vive en |
|---|---|
| Modelo de dominio (este doc) | `docs/domain.md` (local) |
| Comportamiento / casos de uso | `openspec/specs/<cap>/spec.md` (Scenarios) |
| Framing de user story ("como X quiero Y") | `proposal.md` del change |
| Backlog / tickets | *(opcional)* — hoy: local. Futuro híbrido: Jira |

> **Nota para el futuro híbrido (Jira).** Si más adelante se adopta Jira: sigue siendo **la capa de backlog**, nunca la fuente de verdad del dominio ni de lo construido. Regla: una sola fuente por tipo de info; el change referencia `JIRA-<id>` de forma cruzada. El dominio y las specs permanecen locales.

---

## Convenciones

### 🧪 El criterio: ¿lo reconocería un odontólogo?

Este documento describe **el negocio**, no cómo se implementa. Ante la duda sobre si algo pertenece aquí, pregúntate si **una persona de la clínica lo entendería sin saber programar**:

| ✅ Sí es dominio | ❌ No es dominio (va a `docs/backend.md` / `architecture.md`) |
|---|---|
| Paciente · Odontograma · Tratamiento · Consentimiento | Flyway · Hibernate · `@MapsId` · BCrypt |
| **Clínica** (la organización) · **quién trabaja aquí y con qué rol** | **Cómo** se aísla una clínica de otra (RLS, `@TenantId`) |
| Que el usuario **inicia sesión** | JWT, claims, `tokenHash`, rotación del refresh |

> Ojo con el error inverso: **`Organization` y `Membership` SÍ son dominio.** Que *"la clínica es el cliente del SaaS"* y que *"esta persona trabaja aquí como administradora"* son hechos del negocio, no detalles técnicos. Lo técnico es **cómo** se garantizan.

- **Nivel de detalle**: aquí se listan entidades y campos **conceptuales** clave. Los tipos exactos, longitudes y validaciones finas se fijan en el `spec.md`/`design.md` de cada capacidad y en la migración Flyway correspondiente.
- Toda entidad tiene `id` (PK) y campos de auditoría (`createdAt`, `updatedAt`) salvo que se indique.
- Identificadores en inglés (convención de código); ver `docs/backend.md`.

---

## Entidades

> Estado: **conceptual / por detallar**. Cada capacidad refina su parte al construirse.
> Se agrupan en dos planos, porque responden a preguntas distintas.

---

# 🏢 Dominio de plataforma — *el SaaS*

*Quién entra al sistema, a qué clínica pertenece y con qué rol.* Es genérico y **reutilizable en cualquier SaaS multi-tenant**, no tiene nada de dental.

### `authentication` → **User** *(identidad global; construida)*
**Identidad** de una persona en la plataforma: existe **una sola vez** (correo único global) y **no tiene rol ni organización propios** (el rol vive en `Membership`). Los `User` son el **staff de la clínica** (administrador, recepción, odontólogos): son quienes inician sesión. Los **pacientes NO son usuarios** (ver `Patient`).
- **Construido**: `email` (único global), la contraseña (**se guarda cifrada, nunca en claro**), `fullName`, `status` (`ACTIVE` | `LOCKED` | `DISABLED`), `createdAt`/`updatedAt`.
- **Construido** (change `update-authentication`, bloqueo por intentos fallidos): `failedLoginAttempts` (contador) + `lockedUntil` (ventana de bloqueo temporal). **Independiente** de `status` — `LOCKED`/`DISABLED` es un bloqueo **administrativo y permanente** (lo levanta una persona); `lockedUntil` es **automático y temporal** (se expira solo). Reutilizar `status` para esto habría obligado a devolverlo a `ACTIVE` al expirar la ventana, resucitando una cuenta que un admin bloqueó a mano.
- **Movido a `Membership`** (en `multi-tenancy`): `role`. **Diferido al change `update-authentication`** (el *perfil*, no el alta): `username` (único), `phone`, `country`.

### `multi-tenancy` → **Organization** *(el tenant; construida)*
La organización cliente del SaaS (una **clínica** es una organización). Es el sujeto del aislamiento de datos de negocio.
- `name`, `slug` (único, **inmutable**), `type` (`OrganizationType`, hoy `CLINIC`), `status` (`ACTIVE` | `SUSPENDED`), `createdAt`/`updatedAt`.
- `trialEndsOn`: último día de su prueba gratis (alta + 29, en fecha de Lima). Lo fija la base; la aplicación no puede cambiarlo. `SUSPENDED` es para el **cierre** de la relación, no para el impago.

### `multi-tenancy` → **OrganizationSettings** *(construida)*
Configuración 1:1 de la organización (punto de extensión).
- `organizationId` (PK/FK, comparte clave con `Organization`), `timezone`, `locale`, `currency`.
- **`businessHours`** (`add-appointments`): para cada día de la semana, cero o más tramos `opens`–`closes` en hora de la clínica (múltiplos de 5 min, sin solaparse). Lo edita solo el `ADMIN`; por defecto lunes a viernes 09:00–18:00, sábado 09:00–13:00 y domingo cerrado.

### `multi-tenancy` → **Membership** *(puente identidad↔organización; construida)*
Define a qué organización pertenece un usuario y **con qué rol**. Es el corazón del modelo multi-tenant. Un usuario puede tener varias membresías (multi-organización). **Una membresía solo nace al aceptar una `Invitation`**, que fija la organización y el rol: el registro público no existe (`update-registration-organization-linking`). El **selector de organización activa** sigue diferido (es re-emitir el token con otro `oid`: una operación de sesión).
- `user` (FK), `organization` (FK), **`role`**, `status` (`ACTIVE` | `INACTIVE` | `SUSPENDED`), único `(user, organization)`, timestamps.
- **El rol vive aquí, no en el `User`** — por eso una misma persona puede ser `ADMIN` en su clínica y `MEMBER` en otra. **Construido: `ADMIN` | `MEMBER`** (`ADR-0016` D7). La capacidad clínica no es un rol: la da la **credencial profesional** (ver `ProfessionalCredential`). La membresía guarda solo su **retiro** en esa clínica: `clinicalCapacityRevokedAt` + `clinicalCapacityRevokedBy` (los dos o ninguno), que solo un `ADMIN` de la organización cambia, nunca sobre sí mismo ni sobre otro `ADMIN`.
- Un `ADMIN` ve y gestiona las membresías de **su** organización activa; cualquier otro usuario solo ve las suyas.

### `staff` → **ProfessionalCredential** *(credencial clínica; construida)*
La habilitación profesional **declarada por el propio profesional** (declaración jurada): es **del usuario**, vale en todas sus clínicas. Nadie más la crea ni la edita; el `ADMIN` de una clínica donde el profesional es miembro solo la **lee**.
- `user` (PK/FK, una por usuario), `copNumber` (solo dígitos, 1–10, **único**: dos personas no declaran el mismo COP), `licensedUntil` (último día de la habilitación, incluido), `swornAt`, timestamps. Sin borrado.
- **Capacidad clínica** (derivada, no almacenada) en la clínica activa: membresía `ACTIVE` + capacidad no retirada + credencial declarada + `licensedUntil` ≥ hoy en **America/Lima**. Estados, en este orden: `INACTIVE_MEMBERSHIP`, `REVOKED`, `NO_CREDENTIAL`, `EXPIRED`, `ENABLED`. Vence sola, sin job.
- **Foto del firmante**: firmar (cerrar la admisión, sellar la nota) exige capacidad y **copia** nombre, COP y `licensedUntil` en el documento sellado (`HistoriaClinica`, `DentalChartBlock`, `ConsultationNote`): una inhabilitación posterior no reescribe lo firmado. Lo sellado antes de la credencial queda sin foto y se muestra como *"firmado antes del registro de credenciales"* (derivado, sin reescribir filas).

### `multi-tenancy` → **Invitation** *(alta del personal; construida)*
La única puerta de entrada al sistema: una invitación **nominativa** (correo obligatorio) a una organización con un rol. El token se entrega **una sola vez, por correo** (la base guarda su hash) y la cuenta solo se crea tras verificar un código de 6 dígitos enviado al mismo correo.
- `organization` (FK), `invitedBy` (FK `User`), `email`, `role` (`ADMIN` | `MEMBER`), `status` (`PENDING` | `ACCEPTED` | `REVOKED`), `expiresAt` (7 días), verificación del código (`verifiedAt`, intentos, vencimiento a los 10 min).
- **Quién emite qué:** un `ADMIN` de clínica solo invita `MEMBER` a su organización; la invitación `ADMIN` la emite **solo** el `PlatformAdmin`, al aprovisionar la clínica.
- Se consume una sola vez (aceptación concurrente: exactamente una gana) y puede revocarse mientras está pendiente.
- **Estado visible para el administrador** (`add-staff`): pendiente, aceptada, revocada o **vencida**. "Vencida" no se guarda: es una pendiente cuya vigencia terminó. Una vencida sigue ocupando el correo (no se emite otra; se reenvía).
- **Reenvío** (`add-staff`): el `ADMIN` de la clínica reenvía una invitación `MEMBER` pendiente o vencida; recibe un enlace y un código nuevos **en la misma invitación**, el enlace anterior deja de funcionar y la vigencia se renueva. Reenviar, revocar, verificar y aceptar se coordinan sobre la misma fila: una invitación aceptada nunca vuelve a pendiente y un enlace anulado nunca registra.

### `multi-tenancy` → **PlatformAdmin** *(autorización global; construida)*
El **operador de Dentdesk**, no de una clínica: aprovisiona organizaciones y emite la invitación de su primer `ADMIN`. Es una fila que marca a un `User` como administrador global — **no** es una `Membership` ni un rol de clínica, y su sesión no tiene organización activa: no ve datos clínicos por ser global.
- `userId` (PK/FK a `User`). Nace por **bootstrap operativo** al arrancar (variables de entorno), nunca por un endpoint público. Operación en `docs/deployment.md` §11.
- **Opera desde la consola de plataforma** (`platform-console`): su sesión es **otra** que la de una clínica, aunque sea la misma persona en el mismo navegador. Dura 8 horas desde que entra y no se alarga; abrir o cerrar una no toca la otra. Cambiar la contraseña desde una clínica sí la cierra, como a todas sus demás sesiones.
- **Regla:** un usuario solo ve sus propias membresías (nunca las de otro). *Cómo* se garantiza, en `docs/backend.md §8.1`.

> **La sesión no se modela aquí.** Que el usuario *inicia sesión*, que la sesión *sabe en qué clínica está* y que *se puede cerrar de verdad* son hechos del negocio; el **cómo** (tokens, rotación, revocación, claims) es implementación de `authentication` — vive en `docs/backend.md §11` y en `openspec/specs/authentication/`.

### `subscriptions` → **SubscriptionPlan + SubscriptionPeriod + SubscriptionPeriodAnnulment** (lo que la CLÍNICA paga a Dentdesk)
No confundir con `patient-billing`. Lo registra solo el `PlatformAdmin`; la clínica ve lo suyo (`add-subscriptions`, [`ADR-0024`](adr/0024-impago-solo-lectura.md)).

**Estado** (derivado en cada consulta con la fecha de Perú; no se guarda ni lo cambia una tarea). Sale de un solo dato, el **último día cubierto**: el mayor entre el fin de la prueba y el del último periodo sin anular.

```mermaid
stateDiagram-v2
    [*] --> TRIAL : alta (30 días)
    TRIAL --> ACTIVE : termina la prueba, con periodo a continuación
    TRIAL --> GRACE : termina la prueba, sin periodo
    ACTIVE --> GRACE : pasa el último día cubierto
    GRACE --> ACTIVE : se registra un periodo
    GRACE --> READ_ONLY : pasan 7 días
    READ_ONLY --> ACTIVE : se registra un periodo
```

Anular el último periodo puede devolver la clínica a cualquier estado anterior, también a solo lectura.

**SubscriptionPlan** (catálogo de Dentdesk)
- `code`, `name`, `listPrice` (mensual; vacío = "consultar", nunca gratis), `active`, módulos **adicionales** (`CLINICAL_IMAGES`, `ELECTRONIC_RECEIPTS`). Lo clínico básico está en todos. En prueba, todos los módulos.

**SubscriptionPeriod** (solo inserción)
- `organization` (FK), `kind` (`PAYMENT` | `COURTESY`), `coversFrom`–`coversUntil`, quién y cuándo lo registró, `requestId` (único: un reintento devuelve el mismo periodo)
- Pago: `plan`, `amount` pactado, `months` (1–24), `transferredOn`, `operationNumber`. Cortesía: `reason`, y conserva el plan que regía.
- **Empieza** al día siguiente del último cubierto, o el día del registro si la clínica ya estaba en solo lectura. Así no hay huecos ni días repetidos.

**SubscriptionPeriodAnnulment** (asiento propio)
- `period` (FK, a lo sumo una), `reason`, `annulledAt`, quién. Solo se anula el último periodo vigente; el anulado sigue visible.

### `organization-branding` → **OrganizationBranding** *(1:1 con Organization; construida)*
Personalización visual de una organización aplicada al app shell. Fila **opcional**: si no existe, la organización usa la marca por defecto del producto; si todos los campos quedan vacíos, la fila se elimina.
- `organizationId` (comparte clave con `Organization`), `brandPrimary` (hex `#RRGGBB`), `brandSecondary`, `logoUrl` (URL `https`). Todos opcionales.
- El tema se **deriva** del color de marca garantizando contraste legible, y respeta el modo claro/oscuro; los colores semánticos (éxito, aviso, error) **no** cambian con la marca. *(Es estética, no dato sensible: ver `ADR-0003` para por qué no lleva aislamiento a nivel de motor.)*

---

# 🦷 Dominio del negocio — *la clínica dental*

*A quién se atiende y qué se le hace.* Aquí vive el conocimiento dental del producto.

> 🔒 **Toda entidad de este bloque pertenece a una clínica**: una clínica **nunca** ve ni modifica los datos de otra. Es la garantía central del SaaS.
>
> **Cómo se implementa esa garantía NO se documenta aquí** (sería duplicarlo, y dos fuentes acaban divergiendo). Vive en un único sitio: **`docs/backend.md §8.1`**.

### `patients` → **Patient**
Ficha clínica-administrativa. Se atienden **menores y adultos**.
- Datos personales: `fullName`, `birthDate` (permite derivar edad e `isMinor`), `sex` (opcional, **enum** `MALE|FEMALE|OTHER`), y el **documento**: `documentType` (**enum** `DNI|CE|PASSPORT`) + `document` (**string**, nunca numérico — ceros a la izquierda, pasaporte alfanumérico). Van **emparejados** (o ambos o ninguno) y el **formato depende del tipo** (DNI=8 díg, CE=9–12, pasaporte=alfanum). Único por clínica (`ADR-0004`, `add-patients` design.md D8).
- Contacto: `phone`, `email`, `address` (los teléfonos son **string con formato**, no numéricos). **El teléfono se puede compartir** entre pacientes de la misma clínica (familias) — no es un error de validación: al chocar, el sistema **avisa** (no bloquea), calculado sobre la clínica activa (`update-patients`, `ADR-0010`).
- **Responsable (para menores)** — campos en el propio Patient: `guardianName`, `guardianRelationship` (**enum** `MOTHER|FATHER|GUARDIAN|OTHER`) y `guardianPhone`, **requeridos** cuando el paciente es menor de edad; `guardianDocument` **opcional** (no siempre está a mano y no debe bloquear la atención).
- **Contacto de emergencia**: `emergencyContactName`, `emergencyContactPhone`, `emergencyContactRelationship` — **obligatorio solo cuando el paciente no tiene teléfono propio** (regla condicional, mismo mecanismo que el responsable de menores); si hay teléfono propio, sigue siendo opcional (`update-patients`, `ADR-0010`).
- **Datos clínicos (anamnesis)** — condicionan el tratamiento: `allergies` (lista; anestesia, penicilina, látex…), `medicalHistory`/`conditions` (diabetes, hipertensión, embarazo, anticoagulantes, cardiopatías…), `currentMedication` (lista). **Se congela desde que el paciente tiene Historia Clínica** (en cualquier estado): lo nuevo se registra como asiento en la nota de consulta, y esta anamnesis se muestra como *registrada al dar de alta, sin autoría clínica* (`update-clinical-history`, `ADR-0020` D6). Borrar las columnas es un `update-patients` futuro.
- **NO es un usuario del sistema.** El paciente es un **cliente de la clínica**: solo un registro. No tiene cuenta, no inicia sesión y no se vincula a ningún `User`. Lo dan de alta el administrador o la recepcionista (que sí son `User`). *Un eventual portal del paciente sería una capacidad futura y añadiría el vínculo en ese momento; hoy queda fuera de alcance.*
- **El paciente pertenece a UNA clínica**, no a la plataforma. La misma persona atendida en dos clínicas son **dos `Patient` distintos**, sin relación entre sí: **ninguna clínica sabe que la otra la atiende**. Los datos demográficos se **duplican** (es el precio de la privacidad) y la información clínica **nunca se comparte**.
  > ⚠️ **El documento (DNI) es único POR CLÍNICA**: la restricción va sobre `(organizationId, document)`, **nunca** sobre `document` a secas — eso impediría que dos clínicas atendieran al mismo paciente.
  >
  > El *porqué*, las alternativas descartadas y el resto de consecuencias: **`ADR-0004`**.
  >
  > Ante un documento duplicado, la respuesta **identifica la ficha existente** (su `id`) para que el cliente pueda ofrecer abrirla directamente, en vez de solo rechazar (`update-patients`, `ADR-0009`).

**Reglas de negocio que impactan el tratamiento** (a cubrir en los `#### Scenario:` de `patients`/`treatments`):
- Paciente **menor de edad** ⇒ requiere responsable y **consentimiento del tutor** (ver `Consent`).
- **Alergias / antecedentes / medicación** ⇒ deben alertarse/mostrarse antes de registrar un tratamiento.
- La **dentición** del odontograma depende de la edad (ver `treatments`).

### `clinical-history` → **HistoriaClinica + ClinicalHistoryDiagnosis + ConsultationNote** *(documento inicial y notas de consulta; construida)*

El documento médico-legal inicial de la atención: **una por paciente, de por vida, por clínica** (misma cardinalidad que `Patient`, `ADR-0004`), con ciclo `DRAFT→COMPLETED`. Prerrequisito de cualquier tratamiento (`ADR-0011`). **No** guarda columnas de filiación — la lee de `Patient` en el mapper, así refleja siempre el dato vigente aun sellada.

**HistoriaClinica**
- `patient` (FK, **único**: una por paciente/clínica), `status` (`DRAFT` | `COMPLETED`), `motivoConsulta`, `enfermedadActual`, `antecedentesPersonales`, `examenClinico`, `pronostico`, `signosVitales` (JSONB), `completedAt`.
- **Patrón revisado/detalle** en alergias, medicación y antecedentes familiares: cada uno lleva un flag `*Revisado` (booleano, afirmativo) + `*Detalle` (texto libre, opcional). Un campo vacío **no** cuenta como revisado — la ausencia se registra afirmando "sin hallazgos", no dejando el campo en blanco. Es dato clínico distinto de `Patient.allergies`/`conditions`/`currentMedication` (esta capacidad **no** los lee, copia ni modifica; retirarlos de `Patient` es un `update-patients` futuro, ver `docs/vision.md §3`).
- El sellado (`DRAFT→COMPLETED`) es **manual, unidireccional y validado en el servidor** (checklist mínimo: motivo, antecedentes personales, examen clínico, pronóstico, los tres flags de revisión, y ≥1 diagnóstico). Una vez `COMPLETED`, la información inicial queda fija — rechazado en el servidor aunque la petición llegue directa a la API, no solo por bloqueo visual.

**ClinicalHistoryDiagnosis**
- `historia` (FK), `cie10Code` (FK lógica al catálogo CIE10), `ubicacion` (`GENERAL` | `PIEZA`), `fdiNumber` (obligatorio solo si `PIEZA`, del conjunto FDI real), `tipoDiagnostico` (`PRESUNTIVO` | `DEFINITIVO` | `REPETIDO` — norma MINSA HIS), `createdAt`/`createdBy` **inmutables**.
- Solo se agrega/edita/elimina **mientras la Historia esté en `DRAFT`**.

**Cie10Code** *(catálogo global, sin aislamiento por clínica — es dato de referencia, no de negocio de una clínica)*
- `code` (PK, incluye códigos **sintéticos** para capítulo/grupo — el JSON oficial MINSA no los trae), `descripcion`, `nivel` (`CAPITULO`|`GRUPO`|`CATEGORIA`|`SUBCATEGORIA`), `parentCode` (autorreferencia — la jerarquía de 4 niveles que el buscador navega, nunca aplana).

> ⚠️ **Estado consultable de habilitación**: `{ status, enabledForTreatment }` por paciente (`true` solo si `COMPLETED`) — es la señal que `treatment-plans`/`treatments` (aún no construidas) consumirán como gate. Se expone ya para no rehacer el contrato después.
>
**ConsultationNote** *(nota de consulta; `update-clinical-history`, `ADR-0020`)* — agregado propio colgado del paciente, no fila hija de la Historia.
- Precondición: Historia `COMPLETED` y paciente **activo**. Una sola `ABIERTA` por paciente; ciclo `ABIERTA → SELLADA`, **sin cierre diario** (eso es de hospitalización). Abierta = borrador editable, descartable solo si está vacía; sellada = inmutable (servicio + triggers `V22`).
- `attendedAt` (cuándo se atendió, lo ingresa el odontólogo: no futura —margen de 1 min— ni anterior a la última sellada) **distinto** de `createdAt` (cuándo se escribió).
- Contenido de NTS 139 §5.2.1 (1), unión de 1.1 d y 1.2: obligatorios para sellar `reason`, `examination`, `treatment` y ≥1 diagnóstico; opcionales `illnessDuration`, `symptomsAndSigns`, `previousTreatment`, `biologicalFunctions`, `auxiliaryExams`, `referral`, `nextAppointmentOn` (solo fecha, posterior al día de la atención en la zona de la clínica).
- `sealedAt`/`sealedBy`: quien sella firma, y es el único que puede corregir.

**ConsultationNoteDiagnosis** — misma forma y reglas que `ClinicalHistoryDiagnosis`, en tabla propia. Un `REPETIDO` exige que el código ya figure en la Historia o en una nota **sellada** del paciente (NTS 139 §4.2.9).

**ConsultationNoteFinding** *(`update-consultation-note-findings`)* — un hallazgo del odontograma **atendido** en la nota: `findingId` → `DentalChartFinding` del mismo paciente y de un odontograma sellado, más una `description` propia (pieza, cara, hallazgo, estado) guardada al marcarlo, para que la nota sellada se lea sin el odontograma. Se marca y desmarca solo con la nota abierta; al sellarla queda fijo. No cambia el hallazgo: sigue rojo hasta el odontograma de evolución (corte B). Desde un hallazgo atendido se **propone** un diagnóstico (ubicación desde el hallazgo + códigos CIE10 sugeridos para los patológicos siempre rojos), que el odontólogo confirma o cambia.

**ConsultationNoteCorrection** — `field` (solo campos de texto), `correctedText`, `reason`; solo sobre nota sellada, solo por `sealedBy`, no sobre un campo vacío. Nunca se modifica ni se borra.

**ClinicalBackgroundEntry** — asiento `ALTA` (categoría `ALERGIA_RAM` | `ANTECEDENTE_PATOLOGICO` | `MEDICACION` + descripción) o `BAJA` (`closesEntryId` → un alta vigente de una nota sellada). **Antecedentes vigentes** = texto de la Historia sellada + altas sin baja + anamnesis de la ficha, cada uno con su origen; se calcula en cada lectura.

> **Pendiente, fuera de esta capacidad** (ver `docs/vision.md §3` y §7): odontograma de evolución sellado con la nota (corte B, `update-dental-chart`), retención legal de **20 años** + archivo pasivo ([`ADR-0018`](adr/0018-cumplimiento-nts-139-y-cop.md) D1 — la cifra anterior, 15 años, era más corta que la legal), la **Ficha Odonto-Estomatológica** que NTS 139 § 5.2.2 numeral 12 exige y esta capacidad no cubre (IHO simplificado, placa blanda/calcificada, alta básica con fecha, odontograma inicial **y final** — `ADR-0018` D2), y diagnóstico sin CIE10 para casos estéticos.

### `appointments` → **Appointment** *(agenda interna)*
Cita de la agenda interna de la clínica ([`add-appointments`](../openspec/changes/archive/2026-11-24-add-appointments/design.md)). La agenda la usa todo el personal (`ADMIN` y `MEMBER`): la cita es dato administrativo (`ADR-0016`). La reserva por el propio paciente es otra capacidad (`public-booking`).
- `patient` (FK compuesta por tenant), `dentist` (FK → User: miembro con **capacidad clínica vigente en la fecha de la cita**, hora de Perú), `startsAt` y `endsAt` (**instantes**; la duración se deriva, múltiplo de 5 entre 10 y 240 min), `reason` (≤500), `status`, `cancellationReason` (solo `CANCELADA`), `consultationNoteId` (solo `ATENDIDA`), `statusChangedAt/By`.
- **Estados**: `AGENDADA` → `ATENDIDA` | `NO_ASISTIO` (desde la hora de inicio) | `CANCELADA` (en cualquier momento). Los tres finales no cambian más. **Reprogramar** (inicio, duración, odontólogo) es una acción sobre una `AGENDADA`, no un estado; no guarda historial.
- **Sin choques**: el mismo odontólogo no tiene dos citas `AGENDADA`/`ATENDIDA` que se pisen (rango semiabierto: contiguas sí). Lo garantiza la base con una restricción de exclusión; `CANCELADA` y `NO_ASISTIO` liberan el hueco.
- **Reglas civiles** (grilla de 5 minutos, "futura", día de la semana, horario de atención) se evalúan en la **zona horaria de la clínica**, nunca la del navegador.
- **Enlace con la nota de consulta**: "Atender con nota" abre la `ConsultationNote` del paciente con la atención igual al inicio de la cita y la enlaza, todo o nada; exige capacidad clínica a quien lo hace. Una cita tiene a lo sumo una nota a la vez; si la nota se descarta (vacía), el enlace vuelve a nulo. La nota no conoce la cita.
- **Horario de atención**: vive en `OrganizationSettings.businessHours` (tramos por día). Toda cita cae completa dentro de un tramo; cambiar el horario no mueve citas existentes.

> **Dos capacidades, no una** (`docs/vision.md §2`). El núcleo clínico se parte por **sustantivo**:
> **`dental-chart`** es el **estado** de la boca (el odontograma) y **`treatments`** son las **acciones** que lo cambian. Juntas necesitaban una "y" y cargaban con cinco entidades: mala granularidad.
> `treatments` **depende de** `dental-chart` (al completarse un tratamiento, actualiza el estado).

### `dental-chart` → **DentalChartBlock + DentalChartFinding** (el odontograma: el ESTADO) *(odontograma inicial; construida)*

El estado dental según **NTS 188** (RM 559-2022), anexo obligatorio de la historia clínica. Notación **FDI/ISO 3950**, denticiones **permanente y temporal**. Modelado como **libro de asientos** ([`ADR-0012`](adr/0012-odontograma-libro-de-asientos.md)) con el catálogo verificado contra el texto oficial ([`ADR-0017`](adr/0017-catalogo-odontograma-nts-188.md)). Sin tabla `Tooth`: las piezas y sus superficies aplicables viven en código (`FdiTooth`).

**DentalChartBlock** *(Aggregate Root: un odontograma fechado)*
- `patient` (FK compuesta por tenant), `type` (`INITIAL`; la evolución llega en la fase 2), `status` (`OPEN` | `SEALED`), `examinedOn` (fecha del evento clínico, NTS 188 5.10/5.11 — no la de creación de la fila), `sealedAt`.
- **`specifications` + `specificationsReviewed`** (5.14: lo que **sí** está en el catálogo pero no cabe dibujado) y **`observations` + `observationsReviewed`** (5.15: lo que la nomenclatura **no** contempla). Dos campos distintos, con el mismo patrón revisado/detalle que la Historia: "revisado y sin nada que anotar" es un dato válido.
- **Uno inicial por paciente/clínica** (índices únicos parciales).
- **Sellado** `OPEN → SEALED`: unidireccional y **atómico con la `HistoriaClinica`** (`CloseAdmissionService`, `ADR-0012` D5): ninguno de los dos queda sellado sin el otro. El checklist exige especificaciones y observaciones revisadas y, si algún hallazgo es de un tipo que la norma obliga a detallar (corona 6.1.3, corona temporal 6.1.4, fluorosis 6.1.5), **texto** en especificaciones. La movilidad no: su grado va en la sigla (6.1.19). No hay un mínimo de hallazgos: una boca sana es un registro válido.
- **Inmutable una vez sellado**, en dos capas: el servicio bloquea el bloque (`FOR UPDATE`) y comprueba `OPEN` antes de toda escritura; los triggers de `V20` impiden a nivel de dato reabrirlo, resellarlo o tocar sus hallazgos.

**DentalChartFinding** *(un hallazgo)*
- `block` (FK compuesta por tenant), `type` + `subtype` (FK al catálogo), `condition` (`GOOD` | `POOR`, solo en los tipos *según el estado*), `grade` (1–3, solo la movilidad).
- **Localización en cinco formas** (`locationKind`): `SURFACE` (pieza + superficie aplicable), `TOOTH`, `BETWEEN_TEETH` (diastema, supernumerario; orden canónico `toothA < toothB`), `TOOTH_RANGE` (prótesis parcial, ortodoncia fija: **un solo** hallazgo) y `ARCH` (superior/inferior). Columnas `toothA`/`toothB`/`surface`/`arch` con un `CHECK` de emparejamiento a prueba de NULL.
- Unicidad de tipo+subtipo por localización: índices parciales por variante; el rango se valida en el servicio con el bloque bloqueado.
- Aviso **no bloqueante** de dentición ↔ edad (pieza temporal en un adulto).

**DentalChartFindingTooth** *(las piezas de un rango)*
- `finding` (FK compuesta por tenant), `position`, `tooth`. Al menos dos piezas y sin repetir (validado en el servicio).

**DentalFindingCatalog** *(catálogo global, dato de referencia sin aislamiento por clínica; cargado por la migración `V16`)*
- PK `(type, subtype)` — los **38 tipos** de NTS 188 con sus subtipos —, `officialAcronym` (la sigla **no es única**: `M` y `S` colisionan, por eso la clave es tipo+subtipo), `scope`, `colorBehavior` (`SIEMPRE_AZUL` | `SIEMPRE_ROJO` | `SEGUN_ESTADO`), `requiresGrade`, `requiresSpecification`, numeral oficial.

> 🎨 **Color** ([`ADR-0017`](adr/0017-catalogo-odontograma-nts-188.md) D1): depende **solo del propio hallazgo** —su tipo y, si aplica, su estado—, nunca de otros de la misma pieza (la regla de "contagio" de `ADR-0012` D2 no existe en la norma). Rojo `#FF0000` / azul `#0000FF` normativos, siempre sobre **fondo blanco**, aunque la app esté en modo oscuro: es un documento legal.
>
> 🔒 **Aislamiento**: las tres tablas de negocio llevan `organization_id` propio con `FORCE ROW LEVEL SECURITY` (la RLS no se hereda por FK) y **FK compuestas** `(organization_id, parent_id)`, para que un hijo no pueda apuntar a un padre de otra clínica.
>
> **Pendiente (fase 2, junto con `update-clinical-history`)**: odontograma de **evolución** (bloques nuevos por evento, comparación entre fechas) y el odontograma **final** que pide NTS 139.

### `treatments` → **TreatmentProcedure + Treatment + TreatmentAnnulment** (las ACCIONES)

Lo que el odontólogo **hizo** y cuánto cuesta (`add-treatments`). Solo lo **realizado**: lo planificado es una intención y vive en `treatment-plans` (`ADR-0012`). Hoy el tratamiento **referencia** piezas y superficies; el asiento automático en el odontograma llega con el odontograma de evolución (fase 2).

**TreatmentProcedure** (tarifario de la clínica; dato **administrativo**, `ADR-0016` D2)
- `name` (único en la clínica sin distinguir mayúsculas), `code` (opcional, único si existe; sin código = `NULL`), `price` (soles, ≥ 0, dos decimales), `active`
- Lo escribe solo el `ADMIN`; lo consulta todo el personal. Se desactiva, **nunca se borra**.

**Treatment** (tratamiento realizado; dato **clínico**, `ADR-0016` D2/D3)
- `patient` (FK), `procedure` (FK) + **copia** de `procedureName`, `procedureCode` y `price` al registrar (el precio es ajustable en el registro; un cambio posterior del tarifario no lo altera)
- `performedOn` (día clínico, no posterior a hoy en la zona de la clínica), `registeredAt` (instante real)
- Ubicación: `locationKind` (`GENERAL` / `TOOTH` con superficies opcionales que apliquen a la pieza / `TOOTH_RANGE` de dos o más piezas en orden), `teeth` y `surfaces` como arreglos en la fila
- `planItem` (FK opcional: el ítem de un plan aceptado que realiza, `add-treatment-plans`)
- `observation` (opcional), `consultationNote` (FK opcional, del mismo paciente; la nota no se modifica y, con tratamientos enlazados, deja de estar vacía y no se descarta)
- Firma: quién lo registró y su credencial **fotografiada** (nombre, COP, "habilitado hasta"), como la admisión y la nota (`ADR-0016` D1)
- Gate: paciente activo con Historia Clínica sellada (`enabledForTreatment`, `ADR-0011`) y capacidad clínica efectiva de quien registra
- **Solo inserción** (`ADR-0014` D4): sin `UPDATE`/`DELETE` para el rol de la aplicación y trigger que rechaza también al dueño. No se edita: se anula y se registra otro.

**TreatmentAnnulment** (anulación como asiento propio)
- `treatment` (FK, a lo sumo una), `reason` (obligatorio), firma fotografiada de quien anula, `annulledAt`
- Solo anula **quien registró** el tratamiento. El estado `REGISTRADO`/`ANULADO` se **deriva** de que exista la anulación; el anulado sigue visible y no suma al total del paciente.

**Leer tratamientos** exige capacidad clínica en la clínica activa: sin ella, `403` con el motivo, nunca una lista vacía o recortada. Para cobrar hay un recurso administrativo aparte, el cargo de `patient-billing` (`ADR-0023`).

> **Descartados del bosquejo:** `DentalNote` (la nota clínica es la nota de consulta, `ADR-0020`) y el `status` `PLANNED`/`IN_PROGRESS`/`DONE` (`ADR-0012`). **Pendiente:** `Consent` — el consentimiento informado como **prueba** (`ADR-0016` D6, `ADR-0007`) llega en un change propio y ⚠️ **bloquea el primer paciente real**.

> **Dentición por edad.** La dentición visible en el odontograma se deriva de `Patient.birthDate`:
> - Menores: **temporal** (51–85) o **mixta** (temporal + permanente en erupción).
> - Adultos: **permanente** (11–48).
> Los hallazgos de `dental-chart` son por pieza FDI y el odontograma dibuja siempre ambas denticiones, así que la dentición mixta se soporta de forma natural (con un aviso no bloqueante si la pieza no corresponde a la edad). Se puede exponer un `dentitionStage` (`TEMPORARY`/`MIXED`/`PERMANENT`) derivado de la edad y ajustable manualmente.

### `treatment-plans` → **TreatmentPlan + TreatmentPlanBlock + TreatmentPlanItem** (la INTENCIÓN y el presupuesto)

Lo que se **propone** hacer, cuánto cuesta y si el paciente lo aceptó (`add-treatment-plans`). Lo realizado es `treatments` (`ADR-0012`); el plan solo organiza y presupuesta. Dato **clínico** (`ADR-0016` D2): leerlo y cambiarlo exige capacidad clínica.

**TreatmentPlan** (el plan)
- `patient` (FK), `status`, `copiedFromPlan` (FK opcional: rehacer uno anulado o abandonado), cierre (`closedAt`, `closedBy`, `closeReason`, obligatorio si se abandona)
- **Un solo plan vivo por paciente** (`BORRADOR`, `PRESENTADO` o `ACEPTADO`), por índice único parcial. Crear exige la Historia Clínica sellada (`ADR-0006`).
- Ciclo: `BORRADOR` → `PRESENTADO` → `ACEPTADO` → `FINALIZADO` (manual, sin ítems pendientes); salidas `ANULADO` (desde borrador o presentado) y `ABANDONADO` (solo desde aceptado, con motivo; lo pendiente queda histórico). Un plan cerrado no se modifica.

**TreatmentPlanBlock** (el presupuesto)
- `plan` (FK), `number` (1 = original; las adendas de `update-treatment-plans` serán 2, 3…), `status` (`BORRADOR`/`PRESENTADO`/`ACEPTADO`/`ANULADO`), presentación (`presentedAt/By`), aceptación firmada por el profesional (firma fotografiada) y `approvedAmount` fijado al aceptar.
- El bloque 1 va con el plan: `BORRADOR`↔`BORRADOR`, `PRESENTADO`↔`PRESENTADO`, `ACEPTADO`/`FINALIZADO`/`ABANDONADO`↔`ACEPTADO`, `ANULADO`↔`ANULADO`. El monto aprobado del plan es la suma de los bloques aceptados.

**TreatmentPlanItem** (un acto del presupuesto)
- `block` (FK), `procedure` (FK) + copia de nombre, código y precio (ajustable en borrador), ubicación (`GENERAL`/`TOOTH`/`TOOTH_RANGE`, mismas reglas que un tratamiento), `position`. Un ítem es un acto: tres obturaciones son tres ítems.
- Editable solo con su presupuesto en borrador. Su avance **se deriva**: `REALIZADO` si un `Treatment` lo apunta (`treatment.planItemId`) sin anulación, `PENDIENTE` si no; anular ese tratamiento lo devuelve a pendiente.

> 🔒 **En la base** (V35): triggers que solo admiten las transiciones del ciclo y congelan lo presentado y lo cerrado, un constraint trigger diferido que exige el par plan ↔ bloque 1 al commit, y un trigger en `treatment` que garantiza un solo tratamiento sin anular por ítem, del mismo paciente y procedimiento y de un plan aceptado, aun ante inserciones directas simultáneas.
>
> **Pendiente:** adendas (`update-treatment-plans`), firma del paciente (con el consentimiento ⚠️), descuento global, métricas (`dashboard`).

### `images` → **Image**
Imagen clínica (radiografía/foto) almacenada en S3.
- `patient` (FK), `treatment` (FK, opcional), `s3Key`, `type` (xray/foto), `uploadedAt`

### `patient-billing` → **PatientPayment + PatientPaymentAnnulment** (la CUENTA del paciente)

Lo que el paciente le debe y le paga a la clínica (`add-patient-billing`). Dato **administrativo**: lo ve y lo registra cualquier miembro, tenga o no capacidad clínica. No emite comprobantes tributarios.

**Cuenta** (vista derivada, no se guarda)
- **Cargos**: uno por cada tratamiento realizado, leídos de `Treatment` con una lista cerrada de datos: fecha, nombre y código del procedimiento, precio, nombre de quien firmó y si está anulado (`ADR-0023`). Lo planificado y no realizado no es deuda.
- **Saldo** = cargos − pagos, sin contar los anulados. Positivo: debe; negativo: saldo a favor.

**PatientPayment** (pago a cuenta: no se imputa a un tratamiento)
- `patient` (FK), `amount` (mayor que cero), `method` (`CASH`/`YAPE`/`PLIN`/`TRANSFER`/`CARD`), `reference` (opcional)
- `paidOn` (día de la clínica, lo fija el servidor), `registeredAt`, quién lo registró y su nombre fotografiado
- `balanceAfter`: el saldo que quedó tras el pago, fijado al registrarlo; es el que dice la constancia siempre
- `requestId` (único por clínica): reenviar la misma solicitud devuelve el mismo pago, no cobra dos veces

**PatientPaymentAnnulment** (anulación como asiento propio)
- `payment` (FK, a lo sumo una), `reason` (obligatorio), `annulledOn`, `annulledAt`, quién y su nombre
- Anula **quien registró** el pago, el mismo día de la clínica, o un `ADMIN` en cualquier momento. El pago anulado sigue visible.

**Solo inserción** (V36), como los tratamientos: ni la aplicación ni el dueño de la base modifican o borran un pago. Las escrituras de un mismo paciente van en serie (bloquean su fila), así `balanceAfter` es exacto.

**Constancia de pago**: PDF generado en el navegador, sin nombrar tratamientos (`ADR-0023` D3); no se guarda. **Caja del día** (solo `ADMIN`): pagos de una fecha y totales por medio, con las anulaciones de pagos de días anteriores aparte.

> **Descartado del bosquejo:** la factura con líneas y estado pendiente/pagada. Tiene forma de comprobante SUNAT, que está fuera del MVP, y duplicaba el precio del tratamiento.

### `inventory` → **InventoryItem**
Insumo/stock de la clínica.
- `name`, `unit`, `stock`, `minStock` (alerta)

### `dashboard`
No introduce entidades propias: **agrega/consulta** las anteriores (citas, ingresos, ocupación).

---

## Vista compuesta: Ficha Dental

La **ficha dental** es una **vista/pantalla** del frontend (no una entidad nueva) que centraliza la atención del paciente. Agrega datos de varias capacidades:

| Bloque de la ficha | Fuente (entidades) | Capacidad |
|---|---|---|
| Cabecera del paciente | `Patient` | `patients` |
| **Odontograma** interactivo (FDI, cinco formas de localización, permanente+temporal) | `DentalChartBlock` + `DentalChartFinding` (+ `DentalChartFindingTooth`) | **`dental-chart`** |
| Registro de **tratamientos** realizados (general, pieza/superficies o rango) | `Treatment` (+ `TreatmentAnnulment`, tarifario `TreatmentProcedure`) | `treatments` |
| **Notas clínicas** de la atención | `ConsultationNote` | `clinical-history` |
| **Cuenta** del paciente: cargos, pagos a cuenta y saldo | `Treatment` (cargos) + `PatientPayment` (+ `PatientPaymentAnnulment`) | `patient-billing` |
| Imágenes (radiografías/fotos) | `Image` | `images` |
| Historial de citas | `Appointment` | `appointments` |

Implicaciones:
- Es **transversal**: se construye de forma incremental a medida que aterrizan sus capacidades. El odontograma interactivo pertenece a `dental-chart`; los tratamientos a `treatments`; los pagos a `patient-billing`; etc.
- La pantalla vivirá en el frontend (probablemente `modules/frontend/src/screens/patients/` o un módulo `treatments`), orquestando componentes de esos módulos (ver `docs/architecture.md`).
- Al specificar `treatments`, sus `#### Scenario:` deben cubrir el odontograma (marcar hallazgo por superficie, registrar/planificar tratamiento en una pieza, agregar nota) — porque de ahí salen los tests.

---

## Diagrama ER (conceptual)

> Preliminar y de alto nivel; se refina por capacidad.

```mermaid
erDiagram
    User ||--o{ Membership : "pertenece vía"
    Organization ||--o{ Membership : "reúne a"
    User ||--o| PlatformAdmin : "administra la plataforma"
    Organization ||--o{ Invitation : "invita a su personal"
    User ||--o{ Invitation : "emite"
    Organization ||--|| OrganizationSettings : "configura"
    Organization ||--o| OrganizationBranding : "personaliza"
    Organization ||--o{ SubscriptionPeriod : "está cubierta por"
    SubscriptionPlan |o--o{ SubscriptionPeriod : "rige en"
    SubscriptionPeriod ||--o| SubscriptionPeriodAnnulment : "anulado por"
    Organization ||--o{ Patient : "atiende a"
    Patient ||--o| HistoriaClinica : "tiene (única, de por vida)"
    HistoriaClinica ||--o{ ClinicalHistoryDiagnosis : "registra"
    Patient ||--o{ ConsultationNote : "atenciones posteriores"
    ConsultationNote ||--o{ ConsultationNoteDiagnosis : "registra"
    ConsultationNote ||--o{ ConsultationNoteCorrection : "se corrige con"
    ConsultationNote ||--o{ ClinicalBackgroundEntry : "registra"
    ConsultationNote ||--o{ ConsultationNoteFinding : "atiende"
    DentalChartFinding ||--o{ ConsultationNoteFinding : "atendido en"
    ClinicalBackgroundEntry |o--o| ClinicalBackgroundEntry : "baja cierra alta"
    Cie10Code ||--o{ ConsultationNoteDiagnosis : "clasifica"
    Cie10Code ||--o{ ClinicalHistoryDiagnosis : "clasifica"
    Cie10Code ||--o{ Cie10Code : "jerarquía (parentCode)"
    User ||--o{ Appointment : "atiende (dentista)"
    Patient ||--o{ Appointment : "reserva"
    Appointment |o--o| ConsultationNote : "atendida con"
    Patient ||--o{ Treatment : "recibe"
    TreatmentProcedure ||--o{ Treatment : "tarifa (copiada)"
    ConsultationNote |o--o{ Treatment : "registrado en"
    Treatment ||--o| TreatmentAnnulment : "anulado por"
    Patient ||--o{ TreatmentPlan : "tiene (uno vivo)"
    TreatmentPlan ||--|{ TreatmentPlanBlock : "presupuesta"
    TreatmentPlanBlock ||--o{ TreatmentPlanItem : "contiene"
    TreatmentPlanItem |o--o{ Treatment : "realizado por"
    Patient ||--o{ Image : "tiene"
    Treatment ||--o{ Image : "documenta"
    Patient ||--o| DentalChartBlock : "odontograma inicial"
    DentalChartBlock ||--o{ DentalChartFinding : "registra"
    DentalChartFinding ||--o{ DentalChartFindingTooth : "abarca (rango)"
    DentalFindingCatalog ||--o{ DentalChartFinding : "clasifica"
    Treatment ||--o| Consent : "requiere (pendiente)"
    Patient ||--o{ PatientPayment : "paga a cuenta"
    PatientPayment ||--o| PatientPaymentAnnulment : "anulado por"

    User {
        Long id PK
        String email UK
        String passwordHash
        String fullName
        String status
    }
    Organization {
        Long id PK
        String name
        String slug UK
        String type
        String status
    }
    OrganizationSettings {
        Long organizationId PK
        String timezone
        String locale
        String currency
        Json businessHours
    }
    OrganizationBranding {
        Long organizationId PK
        String brandPrimary
        String brandSecondary
        String logoUrl
    }
    Membership {
        Long id PK
        Long userId FK
        Long organizationId FK
        String role
        String status
    }
    PlatformAdmin {
        Long userId PK
    }
    Invitation {
        Long id PK
        Long organizationId FK
        Long invitedBy FK
        String email
        String role
        String status
        Instant expiresAt
        Instant verifiedAt
    }
    Patient {
        Long id PK
        Long organizationId FK
        String fullName
        DocumentType documentType
        String document
        Date birthDate
        Sex sex
        String phone
        String email
        String address
        String guardianName
        GuardianRelationship guardianRelationship
        String guardianDocument
        String guardianPhone
        String emergencyContactName
        String emergencyContactPhone
        String emergencyContactRelationship
        JSONB allergies
        JSONB conditions
        JSONB currentMedication
        PatientStatus status
    }
    HistoriaClinica {
        Long id PK
        Long organizationId FK
        Long patientId FK "UK"
        String status
        String motivoConsulta
        String antecedentesPersonales
        Boolean alergiasRevisado
        Boolean medicacionRevisado
        Boolean antecedentesFamiliaresRevisado
        DateTime completedAt
    }
    ClinicalHistoryDiagnosis {
        Long id PK
        Long organizationId FK
        Long historiaId FK
        String cie10Code FK
        String ubicacion
        Int fdiNumber
        String tipoDiagnostico
        DateTime createdAt
        Long createdBy
    }
    ConsultationNote {
        Long id PK
        Long organizationId FK
        Long patientId FK "UK parcial ABIERTA"
        String status
        DateTime attendedAt
        String reason
        String examination
        String treatment
        Date nextAppointmentOn
        DateTime sealedAt
        Long sealedBy
    }
    ConsultationNoteFinding {
        Long id PK
        Long noteId FK
        Long findingId FK
        String description
        DateTime createdAt
        Long createdBy
    }
    ConsultationNoteCorrection {
        Long id PK
        Long noteId FK
        String field
        String correctedText
        String reason
        DateTime createdAt
        Long createdBy
    }
    ClinicalBackgroundEntry {
        Long id PK
        Long patientId FK
        Long noteId FK
        String category
        String kind
        String description
        Long closesEntryId FK "UK"
    }
    Cie10Code {
        String code PK
        String descripcion
        String nivel
        String parentCode FK
    }
    Appointment {
        Long id PK
        Long patientId FK
        Long dentistUserId FK
        Instant startsAt
        Instant endsAt
        String status
        String reason
        String cancellationReason
        Long consultationNoteId FK
        Instant statusChangedAt
        Long statusChangedBy FK
    }
    TreatmentProcedure {
        Long id PK
        Long organizationId FK
        String name "UK por clínica (sin mayúsculas)"
        String code "opcional, UK por clínica"
        Decimal price
        Boolean active
    }
    Treatment {
        Long id PK
        Long organizationId FK
        Long patientId FK
        Long procedureId FK
        String procedureName "copia"
        String procedureCode "copia"
        Decimal price "copia, ajustable"
        Date performedOn
        String locationKind
        Short[] teeth
        String[] surfaces
        String observation
        Long consultationNoteId FK
        Long signedByUserId FK
        String signerCopNumber
        Instant registeredAt
    }
    TreatmentAnnulment {
        Long id PK
        Long organizationId FK
        Long treatmentId FK "UK"
        String reason
        Long signedByUserId FK
        Instant annulledAt
    }
    DentalChartBlock {
        Long id PK
        Long organizationId FK
        Long patientId FK "UK por type INITIAL"
        String type
        String status
        Date examinedOn
        DateTime sealedAt
        String specifications
        Boolean specificationsReviewed
        String observations
        Boolean observationsReviewed
    }
    DentalChartFinding {
        Long id PK
        Long organizationId FK
        Long blockId FK
        String type FK
        String subtype FK
        String condition
        Int grade
        String locationKind
        Int toothA
        Int toothB
        String surface
        String arch
    }
    DentalChartFindingTooth {
        Long id PK
        Long organizationId FK
        Long findingId FK
        Int position
        Int tooth
    }
    DentalFindingCatalog {
        String type PK
        String subtype PK
        String officialAcronym
        String scope
        String colorBehavior
        Boolean requiresGrade
        Boolean requiresSpecification
    }
    Consent {
        Long id PK
        Long treatmentId FK
        String type
        String grantedBy
        DateTime signedAt
        String document
    }
    Image {
        Long id PK
        Long patientId FK
        Long treatmentId FK
        String s3Key
        String type
    }
    PatientPayment {
        Long id PK
        Long organizationId FK
        Long patientId FK
        Decimal amount
        String method
        String reference
        Date paidOn
        Instant registeredAt
        Long registeredByUserId FK
        String registeredByName "fotografiado"
        Decimal balanceAfter "fijado al pagar"
        Uuid requestId "UK por clínica"
    }
    PatientPaymentAnnulment {
        Long id PK
        Long organizationId FK
        Long paymentId FK "UK"
        String reason
        Date annulledOn
        Instant annulledAt
        Long annulledByUserId FK
        String annulledByName "fotografiado"
    }
    InventoryItem {
        Long id PK
        String name
        String unit
        Int stock
        Int minStock
    }
```

---

## Cómo se actualiza este documento

1. Al proponer una capacidad (`/opsx:propose`), su `design.md` detalla las entidades/campos nuevos.
2. Al implementarla, la migración Flyway crea el esquema real.
3. Al archivar el change, se **consolida** aquí la parte del dominio afectada (entidades, campos, relaciones y reglas ya construidas), manteniendo el ER al día.
