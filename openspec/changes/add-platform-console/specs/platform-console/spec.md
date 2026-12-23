# Spec Delta: platform-console

## Purpose

Interfaz con la que el administrador de plataforma opera Dentdesk: consulta las clínicas y su suscripción, registra
pagos y cortesías, anula periodos, fija precios y da de alta clínicas, sobre las reglas de `subscriptions` y
`multi-tenancy`.

## ADDED Requirements

### Requirement: Acceso a la consola
El sistema SHALL ofrecer la consola bajo `/platform`, con su propio login en `/platform/login` y su propio layout, sin la navegación ni los avisos de la clínica. Las pantallas de la consola SHALL exigir una sesión de plataforma; una sesión de clínica SHALL NOT dar acceso. El login de la clínica SHALL NOT enlazar a la consola.

#### Scenario: Sin sesión de plataforma
- **WHEN** alguien sin sesión de plataforma abre una pantalla de la consola
- **THEN** el sistema lo lleva a `/platform/login`

#### Scenario: Con sesión de clínica pero sin la de plataforma
- **WHEN** un usuario con sesión de clínica abre `/platform/clinics`
- **THEN** el sistema lo lleva a `/platform/login` y no muestra datos de la plataforma

#### Scenario: Recarga con sesión de plataforma vigente
- **WHEN** el administrador de plataforma recarga una pantalla de la consola dentro de las 8 horas de su sesión
- **THEN** el sistema restaura la sesión sin pedir la clave y lo deja en la misma pantalla

#### Scenario: El login de la clínica no muestra la consola
- **WHEN** un visitante abre el login de la clínica
- **THEN** no ve ningún enlace ni mención a la consola de plataforma

### Requirement: Login de la consola
El sistema SHALL permitir iniciar sesión en la consola con correo y contraseña, llevando a la lista de clínicas. Ante un rechazo SHALL mostrar un único mensaje que no revele si falló el correo, la clave, el rol o el bloqueo. La consola SHALL ofrecer cerrar la sesión.

#### Scenario: Login correcto
- **WHEN** un administrador de plataforma ingresa sus datos correctos en `/platform/login`
- **THEN** el sistema lo lleva a la lista de clínicas

#### Scenario: Login rechazado
- **WHEN** el login de plataforma se rechaza
- **THEN** la pantalla muestra un mensaje único de datos incorrectos o cuenta bloqueada temporalmente, y conserva el correo escrito

#### Scenario: Cerrar sesión
- **WHEN** el administrador de plataforma cierra sesión desde la consola
- **THEN** el sistema lo lleva a `/platform/login` y una recarga no restaura la sesión

#### Scenario: Sesión vencida mientras trabaja
- **WHEN** pasan las 8 horas de la sesión y el administrador hace una acción
- **THEN** el sistema lo lleva a `/platform/login` avisando que la sesión venció
- **AND** no registra la acción

### Requirement: Lista de clínicas
El sistema SHALL mostrar todas las clínicas con su nombre, `slug`, estado de suscripción, último día cubierto y días restantes, de la que vence antes a la que vence después, y SHALL permitir filtrarlas por nombre o `slug`. Cada clínica SHALL llevar a su detalle.

#### Scenario: Orden por vencimiento
- **WHEN** hay una clínica en solo lectura, otra en gracia y otra al día
- **THEN** la lista las muestra en ese orden, cada una con su estado y su último día cubierto

#### Scenario: Buscar una clínica
- **WHEN** el administrador escribe parte del nombre o del `slug`
- **THEN** la lista muestra solo las clínicas que coinciden, sin perder el orden

#### Scenario: Búsqueda sin resultados
- **WHEN** ninguna clínica coincide con lo escrito
- **THEN** la lista dice que no hay coincidencias y ofrece limpiar la búsqueda

#### Scenario: Error al cargar
- **WHEN** la lista no se puede cargar
- **THEN** la pantalla muestra el error y ofrece reintentar

### Requirement: Detalle de una clínica
El sistema SHALL mostrar en el detalle el nombre, el `slug`, el estado y el último día cubierto de la clínica, y sus periodos del más reciente al más antiguo con tipo, fechas, plan, monto, meses, número de operación, motivo y quién lo registró. Los anulados SHALL verse como anulados, con su motivo.

#### Scenario: Historial completo
- **WHEN** el administrador abre una clínica con dos pagos, uno anulado, y una cortesía
- **THEN** ve los tres periodos del más reciente al más antiguo y el anulado marcado con su motivo

#### Scenario: Clínica que no existe
- **WHEN** el administrador abre el detalle de una clínica que no existe
- **THEN** la pantalla dice que no se encontró y ofrece volver a la lista

### Requirement: Registrar un pago desde el detalle
El sistema SHALL permitir registrar un pago solo desde el detalle de una clínica, con plan, monto total, meses, fecha de la transferencia y número de operación, validados como en la API. Antes de guardar SHALL pedir confirmación repitiendo clínica, `slug`, monto, meses y número de operación. Al guardar SHALL mostrar qué fechas cubrió el pago.

#### Scenario: Pago registrado
- **WHEN** el administrador completa el pago, confirma y la API lo acepta
- **THEN** la pantalla muestra desde y hasta qué fecha cubre el pago
- **AND** el detalle y el estado de la clínica se actualizan

#### Scenario: Confirmación cancelada
- **WHEN** el administrador cancela la confirmación
- **THEN** no se registra nada y el formulario conserva los datos

#### Scenario: Datos inválidos
- **WHEN** el monto es cero o tiene más de 2 decimales, los meses están fuera de 1 a 24, la fecha de transferencia es futura en Perú o falta el plan, la fecha o el número de operación
- **THEN** el formulario marca el campo antes de enviar y no se registra nada

#### Scenario: La API rechaza el pago
- **WHEN** la API responde con un error de validación sobre un campo
- **THEN** el formulario muestra el error en ese campo

### Requirement: Un reintento desde la consola no duplica el registro
El sistema SHALL generar un identificador de solicitud por cada pago o cortesía que se intenta registrar, y SHALL reutilizarlo al reintentar ese mismo registro tras un fallo de red, para que la API no lo duplique. Un registro nuevo SHALL llevar un identificador nuevo.

#### Scenario: Fallo de red y reintento
- **WHEN** la conexión falla al registrar un pago y el administrador reintenta con los mismos datos
- **THEN** la consola reenvía el mismo identificador y queda un solo periodo

#### Scenario: Segundo pago real
- **WHEN** después de registrar un pago el administrador registra otro en la misma clínica
- **THEN** la consola envía un identificador nuevo y quedan dos periodos

#### Scenario: Cambio de datos después de un fallo
- **WHEN** la conexión falla al registrar un pago y el administrador corrige un dato antes de reintentar
- **THEN** la consola envía un identificador nuevo con los datos corregidos

#### Scenario: La API dice que el identificador ya se usó con otros datos
- **WHEN** la API responde que el identificador de la solicitud ya se usó con otros datos
- **THEN** la pantalla lo explica, conserva el formulario y genera un identificador nuevo para el siguiente intento

### Requirement: Dar días de cortesía
El sistema SHALL permitir dar días de cortesía desde el detalle de una clínica, con la cantidad de días y un motivo obligatorio, pidiendo confirmación antes de guardar y mostrando después qué fechas cubren.

#### Scenario: Cortesía registrada
- **WHEN** el administrador da 15 días con un motivo y confirma
- **THEN** la pantalla muestra las fechas que cubre la cortesía y el detalle se actualiza

#### Scenario: Cortesía inválida
- **WHEN** los días están fuera de 1 a 365 o falta el motivo
- **THEN** el formulario marca el campo y no se registra nada

#### Scenario: La API rechaza la cortesía
- **WHEN** la API responde con un error de validación sobre un campo
- **THEN** el formulario muestra el error en ese campo y conserva los datos

### Requirement: Anular el último periodo vigente
El sistema SHALL ofrecer anular solo en el último periodo vigente de la clínica, con un motivo obligatorio y una confirmación que avise que deja de cubrir al instante. Si la API responde que hay un periodo posterior sin anular, SHALL decirlo y refrescar el detalle.

#### Scenario: Anulación correcta
- **WHEN** el administrador anula el último periodo vigente con un motivo y confirma
- **THEN** el periodo aparece como anulado con su motivo y el estado de la clínica se actualiza

#### Scenario: Periodos que no se pueden anular
- **WHEN** el detalle muestra periodos anteriores al último vigente, o ya anulados
- **THEN** esos periodos no ofrecen anular

#### Scenario: Otro periodo posterior apareció
- **WHEN** la API rechaza la anulación porque hay un periodo posterior sin anular
- **THEN** la pantalla explica que hay que anular primero el más reciente y refresca el detalle

### Requirement: Precios de los planes
El sistema SHALL mostrar cada plan con su nombre, si se ofrece y su precio de lista mensual, o que todavía no tiene precio, y SHALL permitir cambiar el precio de lista con confirmación. El precio de lista SHALL NOT cambiar pagos ya registrados.

#### Scenario: Fijar el precio de un plan sin precio
- **WHEN** el administrador fija 120.00 al plan Básico, que no tenía precio, y confirma
- **THEN** el plan muestra 120.00 como precio de lista

#### Scenario: Precio inválido
- **WHEN** el precio es cero, negativo o tiene más de 2 decimales
- **THEN** el formulario marca el campo y no cambia nada

#### Scenario: La API rechaza el precio
- **WHEN** la API rechaza el cambio de precio
- **THEN** la pantalla muestra el error y el plan conserva su precio anterior

### Requirement: Alta de clínica desde la consola
El sistema SHALL permitir dar de alta una clínica con su nombre y el correo de su primer administrador, validados como en la API. Al terminar SHALL mostrar la clínica creada, a qué correo se envió la invitación y hasta cuándo vale, y la clínica SHALL aparecer en la lista.

#### Scenario: Alta correcta
- **WHEN** el administrador da de alta "Clínica Sonrisas" con un correo válido
- **THEN** la pantalla muestra la clínica, el correo invitado y el vencimiento de la invitación
- **AND** la clínica aparece en la lista en prueba

#### Scenario: Datos inválidos
- **WHEN** el nombre tiene menos de 2 caracteres, el correo no es válido o supera 254 caracteres
- **THEN** el formulario marca el campo y no da de alta nada

#### Scenario: La API rechaza el alta
- **WHEN** la API rechaza el alta con un error de validación sobre un campo
- **THEN** el diálogo muestra el error en ese campo, conserva los datos y no aparece ninguna clínica nueva
