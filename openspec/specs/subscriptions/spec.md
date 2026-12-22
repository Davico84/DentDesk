# subscriptions Specification

## Purpose

Lo que la clínica paga por usar Dentdesk: su prueba gratis, los periodos que pagó o recibió de cortesía, el plan y los
módulos que habilita, y qué puede hacer cuando se atrasa. No es lo que el paciente le paga a la clínica, que es
`patient-billing`.

## Requirements

### Requirement: Prueba gratis al dar de alta una clínica
El sistema SHALL otorgar a toda clínica nueva una prueba de 30 días calendario, contando el día del alta, con todos los módulos habilitados y sin registrar ningún pago.

#### Scenario: Clínica recién dada de alta
- **WHEN** la plataforma da de alta una clínica el 1 de marzo
- **THEN** la clínica está en prueba hasta el 30 de marzo inclusive y su personal trabaja sin límites

#### Scenario: El administrador acepta tarde la invitación
- **WHEN** el primer administrador crea su cuenta 10 días después del alta
- **THEN** la prueba termina en la misma fecha que si la hubiera creado el primer día

### Requirement: Clínicas anteriores a las suscripciones
El sistema SHALL tratar a toda clínica existente al activar las suscripciones como si iniciara ese día una prueba de 30 días, sin importar cuándo se dio de alta.

#### Scenario: Clínica creada hace meses
- **WHEN** las suscripciones se activan el 5 de enero y una clínica existía desde octubre
- **THEN** la clínica está en prueba hasta el 3 de febrero inclusive

### Requirement: Estado de la suscripción según la fecha
El sistema SHALL calcular en cada consulta el estado de la clínica con la fecha de Perú: en prueba o al día hasta el último día cubierto inclusive, en gracia durante los 7 días siguientes y en solo lectura después. El cambio de estado SHALL NOT depender de una tarea programada ni de que alguien inicie sesión.

#### Scenario: Último día cubierto
- **WHEN** la cobertura de una clínica termina el 30 de marzo y son las 23:30 del 30 de marzo en Perú
- **THEN** la clínica sigue en prueba o al día, aunque en UTC ya sea 31 de marzo

#### Scenario: Primer día de gracia
- **WHEN** la cobertura terminó el 30 de marzo y es 31 de marzo en Perú
- **THEN** la clínica está en gracia y todo funciona

#### Scenario: Último día de gracia
- **WHEN** la cobertura terminó el 30 de marzo y es 6 de abril en Perú
- **THEN** la clínica sigue en gracia

#### Scenario: Fin de la gracia
- **WHEN** la cobertura terminó el 30 de marzo y es 7 de abril en Perú
- **THEN** la clínica está en solo lectura, sin que nadie haya ejecutado ninguna acción

### Requirement: Solo lectura por impago
Mientras la clínica está en solo lectura, el sistema SHALL rechazar toda operación de su personal que cree, modifique o elimine datos de la clínica, sea cual sea el rol, con un error que identifique el motivo. El rechazo SHALL aplicarse en el servidor también a las operaciones que se agreguen en el futuro, salvo que se exceptúen de forma explícita.

#### Scenario: Registrar en solo lectura
- **WHEN** un miembro de una clínica en solo lectura intenta crear un paciente, agendar una cita, firmar una nota o registrar un pago de un paciente
- **THEN** el sistema lo rechaza indicando que la clínica está en solo lectura por su suscripción
- **AND** no guarda nada

#### Scenario: Operación nueva sin declarar
- **WHEN** se agrega al sistema una operación de escritura de la clínica y nadie la menciona en las excepciones
- **THEN** la operación queda rechazada en solo lectura

#### Scenario: Sesión iniciada antes del corte
- **WHEN** un usuario con la sesión abierta intenta guardar después de que termina la gracia
- **THEN** el sistema lo rechaza, sin esperar a que su sesión se renueve

#### Scenario: Reactivación inmediata
- **WHEN** la plataforma registra el pago de una clínica en solo lectura
- **THEN** la siguiente operación de su personal se acepta sin volver a iniciar sesión

#### Scenario: Otra clínica no se ve afectada
- **WHEN** la clínica A está en solo lectura y la clínica B al día
- **THEN** el personal de B registra con normalidad

### Requirement: La lectura nunca se corta por impago
En solo lectura, el sistema SHALL seguir permitiendo consultar e imprimir toda la información de la clínica con los mismos permisos de siempre, incluidas las historias clínicas y los documentos que ya se podían emitir.

#### Scenario: Consultar una historia clínica
- **WHEN** un odontólogo habilitado de una clínica en solo lectura abre la historia y el odontograma de un paciente
- **THEN** el sistema los muestra completos

#### Scenario: Documentos del paciente
- **WHEN** un miembro de una clínica en solo lectura abre un presupuesto o la constancia de un pago ya registrado
- **THEN** puede imprimirlo o compartirlo

#### Scenario: Los permisos no cambian
- **WHEN** un miembro sin capacidad clínica de una clínica en solo lectura pide una historia clínica
- **THEN** el sistema la deniega por el mismo motivo de siempre

### Requirement: La cuenta personal sigue operativa en solo lectura
En solo lectura, el sistema SHALL permitir iniciar y cerrar sesión, renovar la sesión, recuperar y cambiar la contraseña, aceptar una invitación ya emitida y actualizar los datos propios del usuario, incluida su credencial profesional.

#### Scenario: Iniciar sesión
- **WHEN** un usuario de una clínica en solo lectura inicia sesión con sus datos correctos
- **THEN** entra a la aplicación

#### Scenario: Cambiar la contraseña
- **WHEN** un usuario de una clínica en solo lectura cambia su contraseña
- **THEN** el cambio se guarda

#### Scenario: Invitación pendiente
- **WHEN** el primer administrador acepta su invitación cuando la clínica ya está en solo lectura
- **THEN** su cuenta se crea y entra a la aplicación en solo lectura

### Requirement: Registrar un pago de la clínica
El sistema SHALL permitir al administrador de plataforma registrar un pago con el plan, el monto mayor que cero, los meses cubiertos (de 1 a 24), la fecha de la transferencia, que no puede ser futura, y el número de operación. El pago SHALL quedar con el plan y el monto pactados en ese momento, sin cambiar cuando cambie el precio de lista.

#### Scenario: Pago mensual
- **WHEN** la plataforma registra S/ 120.00 por 1 mes del plan Básico con su número de operación
- **THEN** el periodo queda registrado con sus fechas, el plan, el monto, la operación y quién lo registró

#### Scenario: Pago anual
- **WHEN** la plataforma registra un pago por 12 meses que empieza a cubrir el 1 de abril de 2027
- **THEN** cubre hasta el 31 de marzo de 2028 inclusive

#### Scenario: Cambio del precio de lista
- **WHEN** el precio de lista del plan sube después de registrado un pago
- **THEN** el pago conserva su monto

#### Scenario: Datos inválidos
- **WHEN** el monto es cero, los meses son 0 o 25, la fecha de la transferencia es posterior a hoy en Perú o falta el número de operación
- **THEN** el sistema rechaza el pago indicando el campo y no guarda nada

#### Scenario: Plan inexistente o retirado
- **WHEN** la plataforma registra un pago con un plan que no existe o ya no se ofrece
- **THEN** el sistema lo rechaza y no guarda nada

#### Scenario: Clínica inexistente
- **WHEN** la plataforma registra un pago para una clínica que no existe
- **THEN** el sistema responde que no existe

### Requirement: Desde cuándo cubre un periodo
Un periodo nuevo SHALL empezar al día siguiente del último día cubierto si la clínica está en prueba, al día o en gracia, y el mismo día del registro si está en solo lectura. Así pagar antes no pierde días y no se cobran los días bloqueados.

#### Scenario: Pago anticipado en la prueba
- **WHEN** la prueba termina el 30 de marzo y el pago de 1 mes se registra el 10 de marzo
- **THEN** cubre del 31 de marzo al 29 de abril

#### Scenario: Pago en gracia
- **WHEN** la cobertura terminó el 30 de marzo y el pago de 1 mes se registra el 4 de abril
- **THEN** cubre del 31 de marzo al 29 de abril

#### Scenario: Pago en solo lectura
- **WHEN** la cobertura terminó el 30 de marzo y el pago de 1 mes se registra el 20 de abril, con una transferencia del 18
- **THEN** cubre del 20 de abril al 19 de mayo

#### Scenario: Dos pagos seguidos
- **WHEN** se registran dos pagos de 1 mes de la misma clínica al mismo tiempo
- **THEN** quedan dos periodos consecutivos, sin días repetidos ni huecos

### Requirement: Días de cortesía
El sistema SHALL permitir al administrador de plataforma otorgar de 1 a 365 días sin cobro con un motivo obligatorio, por ejemplo para extender una prueba o compensar una caída. La cortesía SHALL seguir la misma regla de inicio que un pago y conservar los módulos que la clínica ya tenía.

#### Scenario: Extender la prueba
- **WHEN** una clínica en prueba hasta el 30 de marzo recibe 15 días de cortesía
- **THEN** queda cubierta hasta el 14 de abril con todos los módulos, y el motivo queda registrado

#### Scenario: Cortesía a una clínica que ya pagó
- **WHEN** una clínica al día con el plan Básico recibe 5 días de cortesía
- **THEN** su cobertura se extiende 5 días con el plan Básico

#### Scenario: Sin motivo o con días fuera de rango
- **WHEN** falta el motivo, o los días son 0 o 366
- **THEN** el sistema rechaza la cortesía y no guarda nada

### Requirement: Un reintento no duplica el periodo
Cada registro de pago o cortesía SHALL llevar un identificador de solicitud. Repetirlo con los mismos datos SHALL devolver el periodo ya registrado; repetirlo con otros datos SHALL rechazarse.

#### Scenario: Respuesta perdida
- **WHEN** la plataforma reenvía el mismo pago con el mismo identificador porque no recibió respuesta
- **THEN** el sistema devuelve el periodo existente y la clínica no gana días de más

#### Scenario: Identificador reutilizado
- **WHEN** llega otro monto, otros meses u otra clínica con un identificador ya usado
- **THEN** el sistema lo rechaza y no guarda nada

### Requirement: Anular un periodo mal registrado
El sistema SHALL permitir al administrador de plataforma anular, con motivo obligatorio, el último periodo vigente de una clínica, sea pago o cortesía. El periodo anulado SHALL dejar de cubrir de inmediato y SHALL seguir visible como anulado.

#### Scenario: Pago cargado a la clínica equivocada
- **WHEN** la plataforma anula el único pago de una clínica cuya prueba terminó hace 20 días
- **THEN** la clínica pasa a solo lectura y el pago figura anulado con su motivo

#### Scenario: No es el último
- **WHEN** la plataforma intenta anular un periodo que tiene otro posterior sin anular
- **THEN** el sistema lo rechaza indicando que primero se anula el más reciente

#### Scenario: Ya anulado
- **WHEN** la plataforma anula un periodo que ya estaba anulado
- **THEN** el sistema lo rechaza

#### Scenario: Sin motivo
- **WHEN** falta el motivo
- **THEN** el sistema rechaza la anulación

### Requirement: Los periodos son inmutables también en la base de datos
Los periodos y sus anulaciones SHALL ser de solo inserción: la base de datos MUST rechazar modificarlos o borrarlos, tanto para la aplicación como para el dueño de las tablas.

#### Scenario: Modificar o borrar directamente
- **WHEN** alguien intenta actualizar, borrar o vaciar (`TRUNCATE`) los periodos o las anulaciones en la base
- **THEN** la base lo rechaza

### Requirement: Planes y módulos
El sistema SHALL mantener un catálogo de planes, cada uno con los módulos que habilita, y SHALL poder responder si una clínica tiene un módulo según el plan del periodo que la cubre. En prueba SHALL tener todos. En gracia o solo lectura SHALL conservar los del último periodo. El catálogo SHALL nacer con el plan Básico, sin módulos extra.

#### Scenario: Clínica con plan Básico
- **WHEN** se consulta si una clínica al día con el plan Básico tiene el módulo de imágenes clínicas
- **THEN** la respuesta es que no

#### Scenario: Clínica en prueba
- **WHEN** se consulta lo mismo para una clínica en prueba
- **THEN** la respuesta es que sí

#### Scenario: Plan con el módulo
- **WHEN** una clínica está cubierta por un plan que incluye imágenes clínicas
- **THEN** la respuesta es que sí

#### Scenario: Pago anticipado durante la prueba
- **WHEN** una clínica en prueba ya pagó el plan Básico, que empieza al terminar la prueba
- **THEN** conserva todos los módulos hasta que termina la prueba

### Requirement: Lo clínico básico no depende del plan
Pacientes, historia clínica, consultas, odontograma, citas, tratamientos, planes de tratamiento, pagos de pacientes, personal y marca SHALL estar disponibles en todos los planes.

#### Scenario: Plan sin módulos extra
- **WHEN** el personal de una clínica al día con el plan Básico usa cualquiera de esas funciones
- **THEN** funciona según sus permisos de siempre

### Requirement: Precio de lista de un plan
El sistema SHALL permitir al administrador de plataforma fijar el precio mensual de lista de un plan. Un plan sin precio definido SHALL mostrarse sin monto, nunca como gratuito.

#### Scenario: Fijar el precio
- **WHEN** la plataforma fija el precio de lista del plan Básico
- **THEN** la pantalla de suscripción de las clínicas muestra ese precio mensual

#### Scenario: Sin precio
- **WHEN** el plan Básico todavía no tiene precio
- **THEN** la pantalla invita a consultar el precio y no muestra S/ 0.00

#### Scenario: Precio inválido
- **WHEN** la plataforma envía un precio de cero o negativo
- **THEN** el sistema lo rechaza

### Requirement: La plataforma consulta las suscripciones
El sistema SHALL permitir al administrador de plataforma listar todas las clínicas con su estado, plan y último día cubierto, de la que vence antes a la que vence después, y ver los periodos de una clínica. SHALL NOT exponer datos de pacientes ni del personal.

#### Scenario: Lista por vencimiento
- **WHEN** la plataforma lista las clínicas y una está en solo lectura, otra en gracia y otra al día
- **THEN** aparecen en ese orden, cada una con su estado y su último día cubierto

#### Scenario: Historial de una clínica
- **WHEN** la plataforma consulta una clínica con dos pagos, uno anulado, y una cortesía
- **THEN** ve los tres periodos, del más reciente al más antiguo, y el anulado marcado con su motivo

### Requirement: Solo la plataforma administra suscripciones
El sistema SHALL rechazar que un usuario de clínica, sea cual sea su rol, registre pagos o cortesías, anule periodos, cambie precios o liste clínicas. Una clínica SHALL ver únicamente su propia suscripción. Que no vea periodos ajenos ni altere su prueba, sus periodos o el catálogo de planes MUST sostenerse también en la base de datos.

#### Scenario: Un ADMIN de clínica intenta registrar su pago
- **WHEN** un `ADMIN` de clínica llama a la operación de registrar pagos
- **THEN** el sistema responde con acceso denegado y no guarda nada

#### Scenario: Periodos de otra clínica
- **WHEN** en el contexto de la clínica A se leen los periodos sin filtrar por clínica
- **THEN** la base devuelve solo los de la clínica A

#### Scenario: Una clínica no puede insertarse un periodo
- **WHEN** en el contexto de una clínica se intenta insertar un periodo, propio o ajeno, directamente en la base
- **THEN** la base lo rechaza

#### Scenario: Una clínica no puede alargar su prueba
- **WHEN** en el contexto de una clínica se intenta cambiar directamente en la base el fin de su prueba
- **THEN** la base lo rechaza

#### Scenario: Una clínica no puede cambiar el catálogo
- **WHEN** en el contexto de una clínica se intenta cambiar directamente en la base un precio o agregar un módulo a un plan
- **THEN** el catálogo queda igual

#### Scenario: Sin sesión
- **WHEN** alguien sin sesión llama a cualquiera de estas operaciones
- **THEN** el sistema responde que debe iniciar sesión

### Requirement: Aviso de vencimiento y de solo lectura
El sistema SHALL avisar dentro de la aplicación al `ADMIN` desde 7 días antes del último día cubierto y durante la gracia, con la fecha en que la clínica pasará a solo lectura. En solo lectura SHALL avisar a todo el personal, sin montos ni fechas de pago para quien no es `ADMIN`.

#### Scenario: Faltan 8 días
- **WHEN** un `ADMIN` entra 8 días antes del último día cubierto
- **THEN** no ve ningún aviso

#### Scenario: Faltan 7 días
- **WHEN** un `ADMIN` entra 7 días antes del último día cubierto
- **THEN** ve cuándo vence y cómo llegar a la pantalla de suscripción

#### Scenario: Ya pagó por adelantado
- **WHEN** faltan 3 días para terminar la prueba y ya hay un periodo pagado a continuación
- **THEN** el `ADMIN` no ve ningún aviso

#### Scenario: En gracia
- **WHEN** un `ADMIN` entra durante la gracia
- **THEN** ve que la suscripción venció y desde qué día quedará en solo lectura

#### Scenario: Personal durante la gracia
- **WHEN** un `MEMBER` entra durante la gracia
- **THEN** no ve ningún aviso

#### Scenario: Personal en solo lectura
- **WHEN** un `MEMBER` entra con la clínica en solo lectura
- **THEN** ve que la clínica está en solo lectura y que debe hablar con su administrador, sin montos

#### Scenario: La clínica pasa a solo lectura con la aplicación abierta
- **WHEN** un usuario intenta guardar y el sistema lo rechaza por solo lectura
- **THEN** ve el motivo y el aviso aparece sin recargar la página

### Requirement: Pantalla de suscripción para el administrador de la clínica
El sistema SHALL mostrar al `ADMIN` el estado de su suscripción, el último día cubierto, el plan, sus periodos con fechas y montos, y cómo comunicarse con Dentdesk para pagar. Un `MEMBER` SHALL NOT acceder a ella.

#### Scenario: Clínica al día
- **WHEN** un `ADMIN` abre la pantalla con un pago vigente
- **THEN** ve "Al día", hasta cuándo, el plan y el pago con su monto

#### Scenario: Clínica en prueba sin pagos
- **WHEN** un `ADMIN` abre la pantalla en la prueba
- **THEN** ve cuántos días le quedan, qué pasa al terminar y cómo pagar

#### Scenario: Periodo anulado
- **WHEN** un `ADMIN` abre la pantalla y tiene un pago anulado
- **THEN** lo ve marcado como anulado

#### Scenario: Disponible en solo lectura
- **WHEN** un `ADMIN` de una clínica en solo lectura abre la pantalla
- **THEN** ve su estado y cómo pagar

#### Scenario: MEMBER
- **WHEN** un `MEMBER` intenta abrir la pantalla por su dirección o pedir esos datos al servidor
- **THEN** el sistema lo deniega y la sección no aparece en su menú
