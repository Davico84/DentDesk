# Proposal

## Why

La clínica ya registra lo que hace y cuánto cuesta (`treatments`, `treatment-plans`), pero Dentdesk no sabe qué pagó
el paciente ni cuánto debe: la recepción lo lleva aparte. Es el paso 4 del corte MVP para vender (`docs/vision.md`
§2.1) y lo último que falta para cubrir la operación diaria de la clínica.

## What Changes

- **Cuenta del paciente**, visible para todo el personal: los cargos salen solos de los tratamientos realizados, los
  pagos se registran a cuenta y el saldo se deriva (cargos − pagos, sin contar lo anulado). Puede quedar a favor.
- **Cargos sin datos clínicos**: la cuenta muestra del tratamiento la fecha, el procedimiento con su código, el precio,
  el nombre del odontólogo y si está anulado. No muestra pieza, nota ni motivo de anulación.
- **Registrar un pago**: monto, medio (efectivo, Yape, Plin, transferencia o tarjeta) y referencia opcional, con la
  fecha del día. Un reintento de red no lo duplica.
- **Anular un pago con motivo**, nunca editarlo ni borrarlo: quien lo registró, el mismo día; el `ADMIN`, siempre.
- **Constancia en PDF** para enviar por WhatsApp: se comparte desde el dispositivo, o se descarga y se abre el chat. No
  lista tratamientos y aclara que no es un comprobante tributario.
- **Caja del día** para el `ADMIN`: los pagos de una fecha por medio de pago, con su total y sus anulaciones.

## Capabilities

### New Capabilities

- `patient-billing`: cuenta del paciente (cargos, pagos y saldo), anulación de pagos, constancia de pago en PDF y caja del día.

### Modified Capabilities

- `treatments`: el requirement de acceso clínico aclara que los cargos de la cuenta, sin datos clínicos, sí los ve el
  personal sin capacidad clínica. Leer tratamientos sigue igual.
- `project-foundation`: la constancia en PDF entra en las excepciones a "sin colores literales", como el odontograma.

## Non-goals

- Comprobantes electrónicos (SUNAT), IGV y pasarela de pago.
- Imputar pagos a tratamientos, cuotas, descuentos y devoluciones de dinero.
- Listado de pacientes con deuda y reportes de ingresos (`dashboard`); cierre o arqueo de caja.
- Pagos con fecha pasada.
- Envío automático por WhatsApp (API de WhatsApp Business, de pago).
- Cobrarle a la clínica por usar Dentdesk (`subscriptions`).

## Impact

- **Base**: migración `V36` con dos tablas nuevas de solo inserción y RLS. No toca tablas existentes.
- **Backend**: dominio `service.billing`, endpoints de cuenta, pagos y caja, contrato OpenAPI.
- **Frontend**: módulo `patient-billing`, pantalla de cuenta en la ficha y sección "Caja" para el `ADMIN`; una
  dependencia nueva para generar el PDF (`jspdf`, MIT), cargada solo al abrir una constancia.
- **Docs**: `ADR-0023` (incluido en este propose) por la excepción acotada a `ADR-0016`; `docs/domain.md` reemplaza el bosquejo `Invoice`.
- **Datos existentes**: los tratamientos ya registrados aparecen como cargos desde el primer día. En producción hay
  solo datos falsos, así que no se migra nada.
