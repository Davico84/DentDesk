# patient-billing Specification

## Purpose

Lo que el paciente le debe y le paga a la clínica: su cuenta con cargos, pagos y saldo, la constancia de cada pago y la
caja del día. Los cargos salen de `treatments`; no emite comprobantes tributarios, y lo que la clínica paga por usar el
producto es `subscriptions`.

## Requirements

### Requirement: Cuenta del paciente

El sistema SHALL mostrar a cualquier miembro activo de la clínica, tenga o no capacidad clínica, la cuenta de un
paciente: un cargo por cada tratamiento realizado, sus pagos y el saldo, que es la suma de los cargos menos la de los
pagos, sin contar los anulados. Los saldos negativos SHALL mostrarse como saldo a favor. La cuenta de un paciente de
otra clínica nunca SHALL ser visible.

#### Scenario: Paciente con deuda
- **WHEN** un miembro consulta la cuenta de un paciente con tratamientos por S/ 120.00 y S/ 70.00 y un pago de S/ 150.00
- **THEN** el sistema muestra los dos cargos, el pago y que debe S/ 40.00

#### Scenario: Saldo a favor
- **WHEN** un paciente sin tratamientos pagó S/ 200.00
- **THEN** la cuenta muestra S/ 200.00 a favor

#### Scenario: Tratamiento anulado
- **WHEN** se anula un tratamiento de S/ 120.00 de un paciente que debía S/ 190.00
- **THEN** el cargo sigue en la cuenta marcado como anulado y el paciente debe S/ 70.00

#### Scenario: Plan aceptado sin realizar
- **WHEN** un paciente aceptó un plan de S/ 900.00 y todavía no se realizó ningún ítem
- **THEN** la cuenta no muestra cargos y el saldo es cero

#### Scenario: Orden de los movimientos
- **WHEN** un paciente tiene cargos y pagos de varios días
- **THEN** la cuenta los muestra juntos por fecha, del más reciente al más antiguo

#### Scenario: Cuenta sin movimientos
- **WHEN** un miembro consulta la cuenta de un paciente sin tratamientos ni pagos
- **THEN** el sistema muestra la cuenta vacía con saldo cero

#### Scenario: Paciente de otra clínica
- **WHEN** un miembro de la clínica A pide la cuenta de un paciente de la clínica B
- **THEN** el sistema responde que no existe

#### Scenario: Sin sesión
- **WHEN** alguien sin sesión pide la cuenta de un paciente
- **THEN** el sistema responde que debe iniciar sesión y no devuelve datos

### Requirement: Cargos sin datos clínicos

La cuenta es dato administrativo (`ADR-0016` D2). De cada tratamiento SHALL exponer solo la fecha de realización, el
nombre y el código del procedimiento, el precio, el nombre de quien lo firmó y si está anulado. SHALL NOT exponer la
ubicación en la boca, la observación, la nota de consulta, la credencial del firmante ni el motivo de la anulación.

#### Scenario: Cuenta vista sin capacidad clínica
- **WHEN** un `MEMBER` sin capacidad clínica consulta la cuenta de un paciente con una resina en la pieza 16 firmada por la Dra. Ríos
- **THEN** ve el cargo con su fecha, "Resina simple", su código, su precio y "Dra. Ríos"
- **AND** la respuesta no trae la pieza, las superficies, la observación, la nota ni el COP

#### Scenario: Motivo de anulación oculto
- **WHEN** un miembro consulta la cuenta de un paciente con un tratamiento anulado
- **THEN** ve que el cargo está anulado, y la respuesta no trae el motivo

#### Scenario: Con capacidad clínica
- **WHEN** un odontólogo habilitado consulta la misma cuenta
- **THEN** recibe los mismos datos que el personal sin capacidad clínica

### Requirement: Registrar un pago a cuenta

Cualquier miembro activo SHALL poder registrar un pago con monto en soles mayor que cero y hasta dos decimales, medio
(efectivo, Yape, Plin, transferencia o tarjeta) y referencia opcional de hasta 60 caracteres. El sistema SHALL fijar
quién lo registró, la fecha del día en la zona de la clínica y el saldo que quedó tras el pago. Un paciente dado de
baja SHALL poder pagar.

#### Scenario: Pago parcial
- **WHEN** un miembro registra S/ 200.00 por Yape con referencia "8812" a un paciente que debe S/ 240.00
- **THEN** el pago queda en la cuenta con la fecha de hoy y quién lo registró, y el paciente debe S/ 40.00

#### Scenario: Pago mayor que la deuda
- **WHEN** un miembro registra S/ 300.00 a un paciente que debe S/ 240.00
- **THEN** el sistema lo acepta y quedan S/ 60.00 a favor

#### Scenario: Monto inválido
- **WHEN** se registra un pago sin monto, de cero, negativo o con tres decimales
- **THEN** el sistema lo rechaza señalando el monto

#### Scenario: Medio inválido
- **WHEN** se registra un pago sin medio o con uno que no está en la lista
- **THEN** el sistema lo rechaza señalando el medio

#### Scenario: Referencia en blanco
- **WHEN** se registra un pago con la referencia vacía o solo con espacios
- **THEN** el sistema lo guarda sin referencia

#### Scenario: Fecha elegida por el cliente
- **WHEN** un cliente envía una fecha pasada al registrar un pago
- **THEN** el pago queda con la fecha de hoy

#### Scenario: De noche en la clínica
- **WHEN** se registra un pago el 10 de diciembre a las 21:00 hora de la clínica
- **THEN** el pago queda con fecha 10 de diciembre

#### Scenario: Paciente dado de baja
- **WHEN** un miembro registra un pago de un paciente dado de baja que tiene deuda
- **THEN** el sistema lo acepta y la deuda baja

#### Scenario: Paciente de otra clínica
- **WHEN** un miembro de la clínica A registra un pago a un paciente de la clínica B
- **THEN** el sistema responde que no existe y no registra nada

### Requirement: Un reintento no duplica el pago

Cada registro de pago SHALL llevar un identificador de solicitud. Si el sistema recibe otra vez el mismo identificador
con los mismos datos, SHALL responder con el pago ya registrado sin crear otro; con datos distintos, SHALL rechazarlo.

#### Scenario: Reintento por una caída de red
- **WHEN** el pago se registró pero la respuesta no llegó, y se reenvía la misma solicitud
- **THEN** el sistema devuelve el pago ya registrado y la cuenta tiene uno solo

#### Scenario: Doble envío simultáneo
- **WHEN** la misma solicitud llega dos veces a la vez
- **THEN** queda registrado un solo pago

#### Scenario: Mismo identificador con otros datos
- **WHEN** llega una solicitud con un identificador ya usado pero con otro monto, medio, referencia o paciente
- **THEN** el sistema la rechaza indicando que esa solicitud ya se usó, y no registra nada

#### Scenario: Dos pagos iguales a propósito
- **WHEN** se registran dos pagos del mismo monto y medio como solicitudes distintas
- **THEN** quedan registrados los dos

### Requirement: Anular un pago con motivo

Quien registró un pago SHALL poder anularlo el mismo día, en la zona de la clínica, y un `ADMIN` en cualquier momento,
con un motivo obligatorio de hasta 500 caracteres. La anulación SHALL ser un asiento propio con el motivo, quién y
cuándo; el pago sigue visible como anulado y deja de contar en el saldo. Un pago SHALL anularse a lo sumo una vez.

#### Scenario: El mismo día por quien lo registró
- **WHEN** un `MEMBER` anula con el motivo "monto equivocado" un pago que registró hoy
- **THEN** el pago se muestra anulado con el motivo, quién y cuándo, y el saldo vuelve a subir

#### Scenario: Al día siguiente por quien lo registró
- **WHEN** un `MEMBER` intenta anular un pago que registró ayer
- **THEN** el sistema responde con acceso denegado indicando que solo el administrador puede anularlo, y el pago no cambia

#### Scenario: Pago registrado por otra persona
- **WHEN** un `MEMBER` intenta anular un pago de hoy que registró otra persona
- **THEN** el sistema responde con acceso denegado y el pago no cambia

#### Scenario: El ADMIN anula un pago anterior
- **WHEN** un `ADMIN` anula con motivo un pago de otro día que registró otra persona
- **THEN** el pago queda anulado

#### Scenario: Sin motivo
- **WHEN** se intenta anular un pago sin motivo, en blanco o con más de 500 caracteres
- **THEN** el sistema lo rechaza señalando el motivo

#### Scenario: Anular dos veces
- **WHEN** se intenta anular un pago ya anulado, incluso con dos anulaciones a la vez
- **THEN** queda una sola anulación y la otra se rechaza indicando que ya está anulado

#### Scenario: Pago de otro paciente o de otra clínica
- **WHEN** se intenta anular un pago que no es de ese paciente o es de otra clínica
- **THEN** el sistema responde que no existe

#### Scenario: Acción no ofrecida
- **WHEN** un `MEMBER` ve en la cuenta un pago que no puede anular
- **THEN** la pantalla no le ofrece anularlo

### Requirement: Pagos inmutables también en la base de datos

Un pago registrado y su anulación SHALL ser inmutables: el sistema no SHALL ofrecer editarlos ni borrarlos, y la base de
datos SHALL rechazar su modificación o borrado aun por una conexión directa.

#### Scenario: Sin operación de edición
- **WHEN** un cliente intenta modificar o borrar un pago por la API
- **THEN** el sistema no ofrece esa operación y el pago conserva sus datos

#### Scenario: Modificación directa en la base
- **WHEN** una conexión con el rol de la aplicación o con el dueño de la base intenta cambiar o borrar un pago o una anulación
- **THEN** la base de datos rechaza la operación y la fila no cambia

### Requirement: Constancia del pago en PDF

El sistema SHALL generar para cada pago una "Constancia de pago" en PDF con el nombre y el color de la clínica, el
paciente, el número, la fecha, el monto en cifras y en letras, el medio, la referencia si la hay, quién registró el pago
y el saldo que quedó tras ese pago. SHALL aclarar que es interna y no reemplaza la boleta, factura o recibo por
honorarios electrónico. SHALL decir "Pago a cuenta" y SHALL NOT mencionar tratamientos. La de un pago anulado SHALL
decir "ANULADO".

#### Scenario: Constancia de un pago
- **WHEN** un miembro abre la constancia de un pago de S/ 200.00 por Yape tras el que el paciente quedó debiendo S/ 40.00
- **THEN** el PDF muestra la clínica, el paciente, el número, la fecha, S/ 200.00, "doscientos con 00/100 soles", "Yape", quién lo registró, "Pago a cuenta", el saldo S/ 40.00 y que no reemplaza el comprobante electrónico

#### Scenario: Sin tratamientos
- **WHEN** se genera la constancia de un paciente con una endodoncia realizada ese día
- **THEN** el PDF no nombra ningún procedimiento

#### Scenario: El saldo no cambia al volver a emitirlo
- **WHEN** después del pago se registran más tratamientos y pagos, y se vuelve a abrir la constancia
- **THEN** la constancia muestra el mismo saldo que la primera vez

#### Scenario: Pago anulado
- **WHEN** se abre la constancia de un pago anulado
- **THEN** el PDF dice "ANULADO" de forma visible

#### Scenario: Logo de la clínica
- **WHEN** la clínica tiene logo y se puede cargar
- **THEN** la constancia lo muestra; si no tiene o no se puede cargar, sale con la inicial y el nombre

#### Scenario: Clínica sin marca elegida
- **WHEN** la clínica no eligió marca
- **THEN** la constancia usa el color del producto

### Requirement: Entregar la constancia por WhatsApp

El sistema SHALL permitir descargar la constancia, compartirla como archivo si el dispositivo lo admite y abrir el chat de
WhatsApp del paciente, o de su responsable si es menor, con un texto que no nombre tratamientos ni montos. Sin un
teléfono utilizable con código de país SHALL NOT ofrecer abrir el chat. El sistema no envía nada por su cuenta.

#### Scenario: Compartir desde el celular
- **WHEN** un miembro toca "Compartir" en un dispositivo que admite compartir archivos
- **THEN** se abre el menú del dispositivo con el PDF adjunto

#### Scenario: Compartir cancelado
- **WHEN** el miembro cierra el menú de compartir sin elegir
- **THEN** la constancia sigue abierta y no se muestra ningún error

#### Scenario: Dispositivo que no comparte archivos
- **WHEN** el dispositivo no admite compartir archivos
- **THEN** no se ofrece "Compartir", y sí "Descargar PDF" y "Abrir WhatsApp"

#### Scenario: Abrir el chat del paciente
- **WHEN** un miembro toca "Abrir WhatsApp" con un paciente adulto cuyo teléfono es "+51 987 654 321"
- **THEN** se abre el chat de ese número con el texto escrito y sin enviar

#### Scenario: Paciente menor
- **WHEN** el paciente es menor de edad
- **THEN** "Abrir WhatsApp" usa el teléfono de su responsable

#### Scenario: Sin teléfono utilizable
- **WHEN** quien debe recibirlo no tiene teléfono o el suyo no lleva código de país
- **THEN** no se ofrece "Abrir WhatsApp" y la constancia se puede descargar

### Requirement: Caja del día

El sistema SHALL mostrar solo al `ADMIN` los pagos de su clínica registrados en una fecha, hoy por defecto, con el
paciente, el monto, el medio, la referencia, la hora y quién lo registró, y el total general y por medio sin contar los
anulados. SHALL mostrar aparte las anulaciones hechas ese día de pagos de días anteriores, sin restarlas del total.
Una fecha futura SHALL rechazarse.

#### Scenario: Pagos de hoy
- **WHEN** un `ADMIN` abre la caja y hoy se registraron S/ 100.00 y S/ 50.00 en efectivo y S/ 200.00 por Yape
- **THEN** ve los tres pagos, efectivo S/ 150.00, Yape S/ 200.00 y total S/ 350.00

#### Scenario: Pago de hoy anulado
- **WHEN** uno de los pagos del día está anulado
- **THEN** la caja lo muestra anulado con el motivo y quién lo anuló, y no lo suma

#### Scenario: Hoy se anuló un pago de ayer
- **WHEN** un `ADMIN` anula hoy un pago de S/ 80.00 registrado ayer
- **THEN** la caja de hoy lo muestra aparte sin restarlo de su total, y la de ayer lo muestra anulado y deja de sumarlo

#### Scenario: Otra fecha
- **WHEN** un `ADMIN` elige una fecha pasada
- **THEN** ve los pagos de ese día

#### Scenario: Día sin pagos
- **WHEN** un `ADMIN` elige un día sin pagos
- **THEN** ve la caja vacía con total cero

#### Scenario: Fecha futura
- **WHEN** un `ADMIN` pide la caja de mañana
- **THEN** el sistema lo rechaza señalando la fecha

#### Scenario: Un miembro que no es ADMIN
- **WHEN** un `MEMBER` pide la caja del día
- **THEN** el sistema responde con acceso denegado y la sección no figura en su menú

#### Scenario: Pagos de otra clínica
- **WHEN** otra clínica registró pagos ese día
- **THEN** la caja no los muestra ni los suma
