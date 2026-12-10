# treatment-plans Specification

## Purpose

El plan de tratamiento del paciente: lo que se propone hacer, cuánto cuesta y si el paciente lo aceptó. Un presupuesto
en ítems con precio que se presenta, se acepta y se cierra, cuyo avance sale de los tratamientos realizados desde sus
ítems. Lo realizado es `treatments`; el cobro, `patient-billing`; las métricas, `dashboard`.

## Requirements

### Requirement: Crear el plan del paciente

El sistema SHALL permitir crear un plan de tratamiento para un paciente activo de la clínica solo si su Historia
Clínica está sellada (`enabledForTreatment`). El plan nace en `BORRADOR` con su presupuesto original vacío. Un paciente
SHALL tener a lo sumo un plan vivo (`BORRADOR`, `PRESENTADO` o `ACEPTADO`), también ante dos creaciones simultáneas.

#### Scenario: Crear con Historia Clínica sellada
- **WHEN** un odontólogo habilitado crea un plan para un paciente con Historia Clínica sellada y sin plan vivo
- **THEN** el sistema crea el plan en `BORRADOR` con un presupuesto original sin ítems

#### Scenario: Historia Clínica sin sellar
- **WHEN** se intenta crear un plan para un paciente cuya Historia Clínica está en `DRAFT` o no existe
- **THEN** el sistema rechaza la creación indicando que la Historia Clínica debe estar sellada

#### Scenario: Paciente inactivo o de otra clínica
- **WHEN** se intenta crear un plan para un paciente archivado o de otra clínica
- **THEN** el sistema rechaza el archivado como inactivo y responde que el de otra clínica no existe

#### Scenario: Ya hay un plan vivo
- **WHEN** se intenta crear un plan para un paciente que ya tiene uno en `BORRADOR`, `PRESENTADO` o `ACEPTADO`
- **THEN** el sistema rechaza la creación e identifica el plan vivo

#### Scenario: Dos creaciones simultáneas
- **WHEN** dos usuarios crean a la vez un plan para el mismo paciente sin plan vivo
- **THEN** solo uno se crea y el otro recibe el rechazo por plan vivo

#### Scenario: Plan nuevo tras cerrar el anterior
- **WHEN** el plan del paciente está `FINALIZADO`, `ABANDONADO` o `ANULADO` y se crea otro
- **THEN** el sistema lo crea y el anterior queda intacto en el historial

### Requirement: Ítems del presupuesto en borrador

Mientras el plan esté en `BORRADOR`, el sistema SHALL permitir agregar, editar y quitar ítems. Cada ítem SHALL llevar un
procedimiento activo del tarifario, una ubicación con las mismas reglas que un tratamiento (`GENERAL`, `PIEZA` con
superficies aplicables o `RANGO`) y un precio copiado del tarifario, ajustable a un importe ≥ 0 con dos decimales. El
total del presupuesto SHALL ser la suma de sus ítems.

#### Scenario: Agregar un ítem
- **WHEN** el odontólogo agrega "Obturación simple" en la pieza 16 con mesial y oclusal a un plan en borrador
- **THEN** el ítem queda con el nombre, el código y el precio del tarifario, y el total del presupuesto lo suma

#### Scenario: Ajustar el precio
- **WHEN** el odontólogo cambia el precio de un ítem de 80.00 a 70.00
- **THEN** el ítem queda en 70.00, el total baja 10.00 y el tarifario sigue en 80.00

#### Scenario: Ítem inválido
- **WHEN** se agrega un ítem con un procedimiento desactivado, una ubicación incoherente o un importe negativo
- **THEN** el sistema rechaza el ítem señalando el campo

#### Scenario: Quitar un ítem
- **WHEN** el odontólogo quita un ítem de un plan en borrador
- **THEN** el ítem desaparece y el total se recalcula

#### Scenario: El tarifario cambia después
- **WHEN** el `ADMIN` sube el precio de un procedimiento que ya está en un ítem
- **THEN** el ítem conserva el precio con que se agregó

### Requirement: Presentar el presupuesto

El sistema SHALL permitir presentar un plan en `BORRADOR` con al menos un ítem, pasándolo a `PRESENTADO`. Desde ese
momento sus ítems, precios y total no SHALL cambiar, aun por una conexión directa a la base de datos. El sistema SHALL
guardar cuándo se presentó y quién.

#### Scenario: Presentar
- **WHEN** el odontólogo presenta un plan en borrador con tres ítems
- **THEN** el plan pasa a `PRESENTADO` con la fecha y quién lo presentó, y su total queda fijo

#### Scenario: Presentar sin ítems
- **WHEN** se intenta presentar un plan sin ítems
- **THEN** el sistema rechaza la operación indicando que el presupuesto está vacío

#### Scenario: Editar un plan presentado
- **WHEN** se intenta agregar, editar o quitar un ítem de un plan `PRESENTADO` o posterior
- **THEN** el sistema rechaza la operación y el presupuesto no cambia

#### Scenario: Modificación directa en la base
- **WHEN** una conexión con el rol de la aplicación intenta cambiar el precio de un ítem de un plan presentado
- **THEN** la base de datos rechaza la operación

### Requirement: Aceptar o anular el presupuesto

El sistema SHALL permitir aceptar un plan `PRESENTADO`, pasándolo a `ACEPTADO` y guardando la fecha, la firma
fotografiada del profesional (nombre, COP y "habilitado hasta") y el monto aprobado, igual al total. El sistema SHALL
permitir anular un plan `BORRADOR` o `PRESENTADO` con motivo opcional, pasándolo a `ANULADO`.

#### Scenario: Aceptar
- **WHEN** el odontólogo registra que el paciente aceptó un plan presentado de S/ 920.00
- **THEN** el plan pasa a `ACEPTADO` con la fecha, su credencial y el monto aprobado de 920.00

#### Scenario: Aceptar un plan no presentado
- **WHEN** se intenta aceptar un plan en `BORRADOR`
- **THEN** el sistema rechaza la operación indicando que primero debe presentarse

#### Scenario: El paciente no acepta
- **WHEN** el odontólogo anula un plan presentado con el motivo "el paciente pidió pensarlo"
- **THEN** el plan pasa a `ANULADO` con el motivo y el paciente puede tener un plan nuevo

#### Scenario: Rehacer con los mismos ítems
- **WHEN** el odontólogo anula un plan presentado y crea uno nuevo copiando sus ítems
- **THEN** el nuevo plan nace en `BORRADOR` con copias editables de esos ítems y el anulado queda intacto

### Requirement: Avance del plan desde los tratamientos realizados

Cada ítem de un plan `ACEPTADO`, `FINALIZADO` o `ABANDONADO` SHALL mostrarse `REALIZADO` si tiene un tratamiento
enlazado sin anular, y `PENDIENTE` si no; en un plan no aceptado los ítems no tienen avance. El estado SHALL derivarse
de los tratamientos, sin guardarse aparte, y el plan SHALL mostrar el monto aprobado, el realizado y el pendiente.

#### Scenario: Ítem realizado
- **WHEN** se registra el tratamiento de un ítem de un plan aceptado
- **THEN** el ítem se muestra `REALIZADO` con el tratamiento enlazado

#### Scenario: Anular el tratamiento de un ítem
- **WHEN** se anula el tratamiento enlazado a un ítem
- **THEN** el ítem vuelve a `PENDIENTE` sin que nadie lo cambie

#### Scenario: Anular el tratamiento de un ítem de un plan finalizado
- **WHEN** se anula el tratamiento enlazado a un ítem de un plan `FINALIZADO`
- **THEN** el ítem se muestra `PENDIENTE`, el realizado del plan baja y el plan sigue `FINALIZADO`

#### Scenario: Plan no aceptado
- **WHEN** se consulta un plan en `BORRADOR`, `PRESENTADO` o `ANULADO`
- **THEN** sus ítems se muestran sin estado de avance y el plan sin montos realizado ni pendiente

#### Scenario: Montos del avance
- **WHEN** un plan aceptado de S/ 920.00 tiene realizados ítems por S/ 120.00
- **THEN** el plan muestra aprobado 920.00, realizado 120.00 y pendiente 800.00

### Requirement: Finalizar o abandonar el plan

El sistema SHALL permitir, solo desde `ACEPTADO`, finalizar el plan si todos sus ítems están realizados y abandonarlo
con motivo obligatorio. Un plan `FINALIZADO`, `ABANDONADO` o `ANULADO` no SHALL volver a otro estado ni modificarse,
aun por una conexión directa a la base; los ítems pendientes de un plan abandonado quedan como históricos.

#### Scenario: Finalizar
- **WHEN** el odontólogo finaliza un plan aceptado con todos sus ítems realizados
- **THEN** el plan pasa a `FINALIZADO` con la fecha y quién lo finalizó

#### Scenario: Finalizar con pendientes
- **WHEN** se intenta finalizar un plan con algún ítem pendiente
- **THEN** el sistema rechaza la operación indicando cuántos ítems faltan

#### Scenario: Abandonar
- **WHEN** el odontólogo abandona un plan aceptado con dos ítems pendientes y el motivo "el paciente no volvió"
- **THEN** el plan pasa a `ABANDONADO` con el motivo, los dos ítems siguen visibles como pendientes y el paciente puede tener un plan nuevo

#### Scenario: Abandonar un plan no aceptado
- **WHEN** se intenta abandonar un plan en `BORRADOR` o `PRESENTADO`
- **THEN** el sistema rechaza la operación indicando que esos planes se anulan

#### Scenario: Plan cerrado modificado en la base
- **WHEN** una conexión con el rol de la aplicación intenta devolver a `ACEPTADO` un plan `ABANDONADO`
- **THEN** la base de datos rechaza la operación

#### Scenario: Abandonar sin motivo
- **WHEN** se intenta abandonar un plan sin motivo
- **THEN** el sistema rechaza la operación señalando el motivo

### Requirement: Acciones sobre el plan con capacidad clínica

Crear, editar, presentar, aceptar, anular, finalizar y abandonar un plan SHALL exigir capacidad clínica efectiva en la
clínica activa a quien lo hace, y cada transición SHALL guardar quién la hizo y cuándo. Una transición desde un estado
que no la admite SHALL rechazarse, también ante dos transiciones simultáneas sobre el mismo plan.

#### Scenario: Sin capacidad clínica
- **WHEN** un usuario sin credencial, con la habilitación vencida o con la capacidad retirada intenta crear o cambiar un plan
- **THEN** el sistema responde con acceso denegado, indica el motivo y no cambia nada

#### Scenario: Transiciones admitidas
- **WHEN** se recorre el ciclo de un plan
- **THEN** solo se admiten `BORRADOR` → `PRESENTADO` o `ANULADO`, `PRESENTADO` → `ACEPTADO` o `ANULADO`, y `ACEPTADO` → `FINALIZADO` o `ABANDONADO`

#### Scenario: Transición no admitida
- **WHEN** se intenta presentar un plan `ACEPTADO`, aceptar uno en `BORRADOR` o abandonar uno `FINALIZADO`
- **THEN** el sistema rechaza la operación indicando el estado actual

#### Scenario: Transición no admitida en la base
- **WHEN** una conexión con el rol de la aplicación salta de `BORRADOR` a `ACEPTADO`, o cambia el estado del plan sin el de su presupuesto
- **THEN** la base de datos rechaza la operación

#### Scenario: Transiciones simultáneas
- **WHEN** dos usuarios aceptan y anulan a la vez el mismo plan presentado
- **THEN** una de las dos se aplica y la otra se rechaza por el estado actual

### Requirement: Planes del paciente solo con capacidad clínica

Los planes son dato clínico (`ADR-0016` D2). El sistema SHALL mostrar el plan vivo del paciente y su historial de
planes cerrados, del más reciente al más antiguo, solo a quien tiene capacidad clínica efectiva en la clínica activa, y
SHALL denegar el acceso a quien no la tiene, con el motivo, sin devolver datos parciales (`ADR-0016` D3).

#### Scenario: Plan vivo e historial
- **WHEN** un odontólogo habilitado consulta los planes de un paciente con un plan aceptado y uno abandonado
- **THEN** el sistema devuelve el aceptado como vivo, con ítems, montos y avance, y el abandonado en el historial con su motivo

#### Scenario: Sin capacidad clínica
- **WHEN** un `MEMBER` o un `ADMIN` sin capacidad clínica pide los planes de un paciente
- **THEN** el sistema responde con acceso denegado e indica el motivo, sin devolver ningún plan

#### Scenario: Plan de otra clínica
- **WHEN** un odontólogo habilitado de la clínica A pide un plan de un paciente de la clínica B
- **THEN** el sistema responde que no existe

### Requirement: Presupuesto imprimible

El sistema SHALL ofrecer imprimir el presupuesto de un plan cuyo presupuesto fue presentado (`PRESENTADO`, `ACEPTADO`,
`FINALIZADO` o `ABANDONADO`) y SHALL NOT ofrecerlo en un plan `BORRADOR` ni `ANULADO`. Imprimir SHALL NOT cambiar el
estado del plan ni registrar nada. Solo puede imprimir quien puede ver los planes del paciente.

#### Scenario: Plan presentado
- **WHEN** un odontólogo habilitado abre el plan presentado de un paciente
- **THEN** el sistema ofrece abrir su presupuesto y, al usarlo, muestra el documento listo para el diálogo de impresión del navegador, sin la navegación de la aplicación

#### Scenario: Plan cerrado que llegó a aceptarse
- **WHEN** un odontólogo habilitado consulta en el historial un plan finalizado o abandonado
- **THEN** el sistema ofrece imprimir su presupuesto, y el documento muestra el estado del plan

#### Scenario: Borrador o anulado
- **WHEN** un odontólogo habilitado consulta un plan en borrador o un plan anulado
- **THEN** el sistema no ofrece imprimir su presupuesto

#### Scenario: Imprimir no cambia el plan
- **WHEN** un odontólogo habilitado imprime el presupuesto de un plan presentado
- **THEN** el plan sigue presentado y su contenido no cambia

#### Scenario: Sin capacidad clínica
- **WHEN** un `MEMBER` o un `ADMIN` sin capacidad clínica abre el documento de un presupuesto
- **THEN** el sistema deniega el acceso con el motivo y no muestra ningún dato del plan

### Requirement: Contenido del presupuesto impreso

El documento SHALL llevar el nombre de la clínica y su logo si lo tiene; los datos del paciente (nombre, documento y
edad), y los del tutor si es menor; el número y la fecha de presentación del presupuesto; cada ítem con su
procedimiento, código, ubicación y precio; el total, y una nota fija de que los precios pueden variar ante hallazgos no
previstos y que cualquier cambio se presenta como un presupuesto nuevo.

#### Scenario: Documento de un presupuesto presentado
- **WHEN** se imprime un presupuesto presentado con una resina en la pieza 16 (MO) a S/ 120.00 y una profilaxis general a S/ 70.00
- **THEN** el documento lista los dos ítems con su ubicación y precio, el total S/ 190.00, la fecha de presentación y la nota sobre variación de precios

#### Scenario: Clínica sin logo propio
- **WHEN** se imprime el presupuesto en una clínica que no cargó su logo
- **THEN** el encabezado muestra solo el nombre de la clínica, sin el logo del producto

#### Scenario: Paciente menor de edad
- **WHEN** se imprime el presupuesto de un paciente menor de edad
- **THEN** el documento muestra al tutor con su parentesco y documento

#### Scenario: Sin avance ni saldo
- **WHEN** se imprime el presupuesto de un plan aceptado con un ítem ya realizado
- **THEN** el documento lista los ítems y el total sin indicar cuáles se realizaron ni cuánto falta

### Requirement: Firmas del presupuesto impreso

El documento SHALL llevar un espacio de firma del paciente, rotulado "Paciente o tutor" si es menor, y uno del
profesional. Si el presupuesto fue aceptado, SHALL mostrar la fecha de aceptación, el monto aprobado y el nombre y COP
del profesional firmante; si solo fue presentado, el espacio del profesional SHALL quedar en blanco, con nombre y COP a
completar a mano.

#### Scenario: Presupuesto aceptado
- **WHEN** se imprime un presupuesto aceptado por una odontóloga con COP 12345
- **THEN** el documento muestra la fecha de aceptación, el monto aprobado y, bajo la firma del profesional, su nombre y "COP 12345"

#### Scenario: Presupuesto solo presentado
- **WHEN** se imprime un presupuesto presentado y aún no aceptado
- **THEN** el espacio del profesional muestra líneas en blanco para su nombre y COP, y no muestra fecha de aceptación ni monto aprobado

#### Scenario: Firma del tutor
- **WHEN** se imprime el presupuesto de un paciente menor de edad
- **THEN** el espacio de firma del paciente dice "Paciente o tutor"
