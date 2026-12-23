# Proposal: add-platform-console

## Why

La plataforma hoy se opera con dos scripts de PowerShell (`clinic-subscription.ps1` y `new-clinic.ps1`): cobrar, dar
días, anular, fijar precios y dar de alta clínicas. Funcionan, pero son frágiles en el uso real — el primer cobro en
producción falló por teclear el correo sin `+platform`, y el error no lo decía — y no escalan a más clínicas. Las reglas
ya están construidas y probadas (`subscriptions`, `multi-tenancy`); falta la interfaz encima.

## What Changes

- **Consola de plataforma** en el mismo SPA, bajo `/platform/...`, con su propio login y su propio layout (sin la barra
  ni los avisos de la clínica). Se entra solo por la URL: el login de la clínica no la enlaza.
- **Lista de clínicas** con su estado y su último día cubierto, de la que vence antes a la que vence después, con
  buscador por nombre o `slug`.
- **Detalle de una clínica** con sus periodos (más reciente arriba, anulados marcados con su motivo) y las acciones:
  registrar un pago, dar días de cortesía y anular el último periodo vigente. El pago se registra solo desde el detalle,
  con una confirmación que repite clínica, `slug`, monto, meses y número de operación; al terminar muestra qué fechas
  cubrió. No hay vista previa de fechas antes de confirmar.
- **Precios**: ver y cambiar el precio de lista mensual de cada plan.
- **Alta de clínica**: nombre + correo del primer administrador; muestra hasta cuándo vale la invitación.
- **Sesión de plataforma renovable** (backend): el login de plataforma pasa a emitir también un token de refresco en una
  cookie propia, separada de la de la clínica por nombre y por path; dura **8 horas desde el login, sin extenderse**. Se
  agregan la renovación y el cierre de sesión de plataforma. Un refresco de clínica no sirve para plataforma ni al revés.

## Capabilities

### New Capabilities

- `platform-console`: la interfaz con la que el administrador de plataforma opera Dentdesk — clínicas, suscripciones,
  precios y altas — sobre las reglas que ya definen `subscriptions` y `multi-tenancy`.

### Modified Capabilities

- `authentication`: se agregan la sesión renovable de plataforma (refresco propio de 8 horas absolutas, renovación y
  cierre de sesión) y la separación entre la sesión de la clínica y la de la plataforma. Los requirements existentes de
  la sesión de clínica no cambian.

## Non-goals

- **Suspender o cerrar una clínica.** Va en un change posterior con explore propio: cerrar toca la retención de la
  historia clínica (NTS 139) y el rol de encargado de Dentdesk (`ADR-0019`); suspender tiene que convivir con
  `ADR-0024` (por impago nunca se corta la lectura).
- **Retirar los scripts.** Quedan como respaldo hasta que la consola esté probada en producción; se borran en un change
  posterior.
- **Cambiar reglas de suscripción** (desde cuándo cubre, gracia, anulación, idempotencia): la consola usa la API tal cual.
- **Vista previa de las fechas** que cubrirá un pago.
- **Varias cuentas de plataforma, roles dentro de la plataforma o auditoría nueva**: la autoría ya queda en cada periodo.
- **Reenviar o revocar la invitación** del primer administrador.
- **Recuperar la contraseña de plataforma**: sigue excluida (`authentication`).

## Impact

- **Backend**: `PlatformAuthController` / `PlatformAuthService` (login con cookie de refresco, `refresh`, `logout`),
  `refresh_tokens` con el tipo de sesión (migración nueva), `RefreshCookieFactory` con la cookie de plataforma. Sin
  cambios en los endpoints de suscripciones ni de alta.
- **Contrato**: `PlatformAuthResponse` y los endpoints nuevos de refresco y cierre; se regenera el cliente orval.
- **Frontend**: módulo nuevo `modules/platform` (pantallas, componentes, hooks de React Query, schemas Zod), un store de
  sesión de plataforma separado del de la clínica, rutas `/platform/...` y el cliente HTTP eligiendo token y refresco
  según la ruta. Estándares en `docs/frontend.md` (§1, §4, regla de skills de diseño).
- **Docs**: `docs/deployment.md` §11 (operar desde la consola; los scripts como respaldo), `docs/vision.md` (estado de
  capacidades).
