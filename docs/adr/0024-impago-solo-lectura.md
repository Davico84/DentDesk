# ADR-0024: Por impago la clínica queda en solo lectura, y la plataforma ve suscripciones sin ver datos clínicos

- **Estado:** Implementado (2026-12-18) en `add-subscriptions`
- **Fecha:** 2026-12-18
- **Decisores:** David Velarde Alvarado
- **Relacionado:** [`ADR-0019`](0019-proteccion-de-datos-ley-29733.md) **D1** (la clínica es la titular; Dentdesk, el encargado) · [`ADR-0022`](0022-cobertura-rls-y-excepciones-por-clinica.md) (clasificación de tablas) · `openspec/specs/multi-tenancy`
- **Fuente normativa:** ninguna nueva. Este ADR **no** afirma que la ley exija mantener la lectura ni que permita cortar la escritura: no se verificó contra un texto oficial.

## Contexto

Dentdesk necesita una consecuencia para la clínica que no paga. La única existente era `Organization.status = SUSPENDED`, que impide iniciar sesión a todo el personal. Pero lo que está detrás no es un servicio cualquiera: son historias clínicas de las que la clínica es titular, y que un odontólogo puede necesitar hoy para saber a qué es alérgico un paciente.

Además, la plataforma necesita registrar pagos de cualquier clínica, y hasta ahora ningún camino suyo leía ni escribía filas de una clínica existente. `ADR-0022` D3 pidió revisar ese punto con cada camino nuevo.

## Decisión

### D1 — El impago quita la escritura, nunca la lectura

Vencida la suscripción hay 7 días de gracia con todo habilitado. Después, la clínica consulta e imprime con los permisos de siempre, pero no crea, modifica ni elimina datos. `SUSPENDED` queda reservado para el **cierre** de la relación, que es una decisión manual y posterior a entregar los datos.

### D2 — Se bloquea por defecto

La regla vive en un solo control que rechaza toda escritura de una clínica. Las excepciones son una lista corta de métodos y rutas exactos, sin comodines (la sesión y los datos de la propia persona). Un endpoint nuevo nace bloqueado.

### D3 — El plan no condiciona lo clínico básico

Pacientes, historia, consultas y odontograma están en todos los planes. Los planes habilitan módulos **adicionales**. Bajar de plan no borra ni oculta lo ya registrado con un módulo: solo impide agregar.

### D4 — La plataforma accede a las suscripciones por la política, no por un contexto prestado

Las tablas de suscripción tienen RLS forzada. La política admite a la clínica del contexto (solo lectura) y a un administrador de plataforma **sin** organización en el contexto. La plataforma **no** fija la clínica como contexto: eso le abriría todas las tablas clínicas, a las que hoy no tiene acceso.

**Deja de valer, y hay que rediseñar, si** una tabla con datos de pacientes o del personal adopta esta misma rama de plataforma, o si un camino de plataforma pasa a fijar `OrganizationContext`.

## Consecuencias

- ✅ Un atraso administrativo no deja a un profesional sin la historia de su paciente.
- ✅ Una clínica no puede alargarse la suscripción aunque un error de la aplicación se lo permita: la base rechaza su `INSERT` y el cambio de su fecha de prueba. No protege de quien tenga la credencial del rol de la aplicación.
- ✅ `ADR-0003` y la invariante de `ADR-0022` D3 siguen en pie: `organization_settings` y `organization_branding` no ganan caminos nuevos.
- ⚠️ La presión para pagar es menor que con un corte total. Se acepta.
- ⚠️ En solo lectura la clínica tampoco puede registrar una atención nueva, y la atención ocurre igual. La registrará en papel o al reactivarse. La gracia y los avisos lo mitigan, no lo eliminan.
- ⚠️ Estas políticas devuelven cero filas a quien no corresponde, en vez de fallar con ruido como las demás: la excepción está en `TenantTableClassification` y en sus pruebas.
- 🔴 **Pendiente antes del primer cliente real:** que un abogado confirme qué puede limitar el contrato por impago, con qué aviso previo, y cómo se entregan los datos al cerrar.

## Alternativas descartadas

- **Corte total por impago** — más presión y casi sin código, pero convierte una deuda en un riesgo para el paciente.
- **No limitar nada y solo avisar** — sin consecuencia, cobrar depende de perseguir a cada clínica.
- **Estado guardado y cambiado por una tarea diaria** — el servidor duerme y un fallo dejaría estados viejos; la fecha basta.
- **Tablas de suscripción sin RLS** — más simple, pero un filtro olvidado mostraría a una clínica los pagos de otra.
