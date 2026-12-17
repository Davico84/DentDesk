# treatments Specification

## Purpose

Registro de lo que el odontólogo **hizo** a un paciente y cuánto cuesta: el tarifario de procedimientos de la
clínica y los tratamientos realizados, firmados por quien tiene capacidad clínica, ubicados en la boca y
enlazables a la nota de consulta. Lo planificado y el presupuesto son `treatment-plans`; el cobro, `patient-billing`.

## Requirements

### Requirement: Tarifario de procedimientos administrado por el ADMIN

El sistema SHALL permitir solo al `ADMIN` de la organización activa dar de alta, editar, desactivar y reactivar
procedimientos del tarifario. Cada procedimiento SHALL tener nombre obligatorio, código opcional (vacío o en blanco
equivale a sin código) y precio en soles mayor o igual a cero con hasta dos decimales. El nombre, y el código si lo
hay, SHALL ser únicos en la clínica sin distinguir mayúsculas. Un procedimiento nunca SHALL borrarse.

#### Scenario: Alta de un procedimiento
- **WHEN** el `ADMIN` da de alta "Obturación simple" con código "D2140" y precio 80.00
- **THEN** el sistema lo guarda activo en el tarifario de su clínica

#### Scenario: Procedimiento sin código
- **WHEN** el `ADMIN` da de alta un procedimiento con el código vacío o solo con espacios
- **THEN** el sistema lo guarda sin código
- **AND** dos procedimientos sin código no chocan entre sí

#### Scenario: Editar un procedimiento
- **WHEN** el `ADMIN` cambia el nombre, el código o el precio de un procedimiento
- **THEN** el sistema guarda los nuevos valores, que rigen para los tratamientos que se registren desde ese momento

#### Scenario: Un miembro que no es ADMIN intenta editar el tarifario
- **WHEN** un `MEMBER` intenta dar de alta, editar, desactivar o reactivar un procedimiento
- **THEN** el sistema responde con acceso denegado y no cambia nada

#### Scenario: Nombre repetido
- **WHEN** el `ADMIN` da de alta o renombra a "obturación simple" y ya existe "Obturación simple" en su clínica
- **THEN** el sistema rechaza la operación señalando que el nombre ya existe

#### Scenario: Código repetido
- **WHEN** el `ADMIN` guarda un procedimiento con el código "d2140" y ya existe "D2140" en su clínica
- **THEN** el sistema rechaza la operación señalando que el código ya existe

#### Scenario: El mismo nombre en otra clínica
- **WHEN** el `ADMIN` de la clínica B da de alta un procedimiento con el mismo nombre y código que uno de la clínica A
- **THEN** el sistema lo guarda, porque cada clínica tiene su propio tarifario

#### Scenario: Datos inválidos
- **WHEN** el `ADMIN` guarda un procedimiento sin nombre, sin precio, con precio negativo o con tres decimales
- **THEN** el sistema rechaza la operación señalando el campo

#### Scenario: Desactivar y reactivar
- **WHEN** el `ADMIN` desactiva un procedimiento y después lo reactiva
- **THEN** mientras está inactivo no se ofrece para registrar tratamientos, y al reactivarlo vuelve a ofrecerse
- **AND** los tratamientos ya registrados con él no cambian

### Requirement: Consulta del tarifario para el personal

El tarifario es dato administrativo (`ADR-0016` D2). El sistema SHALL permitir a cualquier miembro activo de la
organización activa consultarlo, con búsqueda por nombre o código y la opción de ver solo los procedimientos
activos. El tarifario de otra clínica nunca SHALL ser visible.

#### Scenario: Listar los procedimientos activos
- **WHEN** un `MEMBER` sin capacidad clínica consulta el tarifario pidiendo solo los activos
- **THEN** el sistema devuelve los procedimientos activos de su clínica con nombre, código y precio

#### Scenario: Buscar por código
- **WHEN** un miembro busca "d21" en el tarifario
- **THEN** el sistema devuelve los procedimientos cuyo nombre o código contiene ese texto, sin distinguir mayúsculas

#### Scenario: Procedimiento de otra clínica
- **WHEN** un miembro de la clínica A pide un procedimiento de la clínica B por su identificador
- **THEN** el sistema responde que no existe

### Requirement: Registrar un tratamiento realizado

El sistema SHALL permitir registrar un tratamiento realizado a un paciente activo de la clínica solo si su
Historia Clínica está sellada (`enabledForTreatment`). El registro SHALL llevar un procedimiento activo del
tarifario, la fecha de realización, no posterior a hoy en la zona horaria de la clínica, y una observación
opcional de hasta 1000 caracteres.

#### Scenario: Registro con Historia Clínica sellada
- **WHEN** un odontólogo habilitado registra "Profilaxis" con fecha de hoy a un paciente con Historia Clínica sellada
- **THEN** el sistema guarda el tratamiento como `REGISTRADO` con su fecha y la fecha y hora del registro

#### Scenario: Historia Clínica en borrador o inexistente
- **WHEN** se intenta registrar un tratamiento a un paciente cuya Historia Clínica está en `DRAFT` o no existe
- **THEN** el sistema rechaza el registro indicando que la Historia Clínica debe estar sellada antes de tratar

#### Scenario: Paciente dado de baja
- **WHEN** se intenta registrar un tratamiento a un paciente archivado
- **THEN** el sistema rechaza el registro indicando que el paciente está inactivo

#### Scenario: Paciente de otra clínica
- **WHEN** se intenta registrar un tratamiento a un paciente de otra clínica
- **THEN** el sistema responde que el paciente no existe y no guarda nada

#### Scenario: Procedimiento inactivo o inexistente
- **WHEN** se intenta registrar un tratamiento con un procedimiento desactivado, inexistente o de otra clínica
- **THEN** el sistema rechaza el registro señalando el procedimiento

#### Scenario: Campos obligatorios ausentes
- **WHEN** se intenta registrar un tratamiento sin procedimiento, sin fecha o sin ubicación
- **THEN** el sistema rechaza el registro señalando cada campo que falta

#### Scenario: Fecha futura
- **WHEN** se intenta registrar un tratamiento con fecha de mañana en la zona horaria de la clínica
- **THEN** el sistema rechaza el registro señalando la fecha

#### Scenario: Tratamiento realizado antes
- **WHEN** se registra un tratamiento con una fecha pasada
- **THEN** el sistema lo guarda con esa fecha de realización y con la fecha y hora real del registro

### Requirement: Precio copiado al registrar

Al registrar un tratamiento, el sistema SHALL copiar en él el nombre, el código y el precio vigentes del
procedimiento. El precio copiado SHALL poder ajustarse en el registro a otro importe mayor o igual a cero con hasta
dos decimales. Un cambio posterior del tarifario nunca SHALL alterar un tratamiento registrado.

#### Scenario: Precio del tarifario
- **WHEN** se registra una obturación cuyo precio en el tarifario es 80.00 sin indicar otro importe
- **THEN** el tratamiento queda con precio 80.00 y con el nombre y código del procedimiento

#### Scenario: Precio ajustado
- **WHEN** se registra la misma obturación indicando un importe de 60.00
- **THEN** el tratamiento queda con precio 60.00 y el tarifario sigue en 80.00

#### Scenario: Importe cero
- **WHEN** se registra un tratamiento indicando un importe de 0.00
- **THEN** el sistema lo guarda con precio 0.00

#### Scenario: El tarifario cambia después
- **WHEN** el `ADMIN` sube el precio de la obturación a 90.00 y renombra el procedimiento
- **THEN** los tratamientos ya registrados siguen mostrando 80.00 y el nombre con que se registraron

#### Scenario: Importe inválido
- **WHEN** se registra un tratamiento con un importe negativo o con tres decimales
- **THEN** el sistema rechaza el registro señalando el importe

### Requirement: Ubicación del tratamiento en la boca

Cada tratamiento SHALL llevar una ubicación: `GENERAL`, `PIEZA` o `RANGO`. Con `PIEZA`, SHALL indicar un número FDI
válido y, opcionalmente, una o más superficies aplicables a esa pieza, sin repetir. Con `RANGO`, SHALL indicar dos o
más piezas FDI válidas y distintas, en el orden en que se registran, sin superficies. Con `GENERAL`, no SHALL llevar
piezas ni superficies.

#### Scenario: Tratamiento general
- **WHEN** se registra una profilaxis con ubicación `GENERAL`
- **THEN** el tratamiento queda sin piezas ni superficies

#### Scenario: Pieza con superficies
- **WHEN** se registra una obturación en la pieza 16 con las superficies mesial y oclusal
- **THEN** el tratamiento queda en la pieza 16 con esas dos superficies

#### Scenario: Pieza sin superficies
- **WHEN** se registra una endodoncia en la pieza 21 sin superficies
- **THEN** el tratamiento queda en la pieza 21 completa

#### Scenario: Superficie que no aplica a la pieza
- **WHEN** se registra un tratamiento en la pieza 11 con la superficie oclusal, o con una superficie repetida
- **THEN** el sistema rechaza el registro señalando la superficie

#### Scenario: Rango de piezas
- **WHEN** se registra un puente con ubicación `RANGO` en las piezas 14, 15 y 16
- **THEN** el tratamiento queda con esas tres piezas en ese orden

#### Scenario: Ubicación incoherente
- **WHEN** se registra un `RANGO` con una sola pieza, con una pieza repetida, con superficies o con un número FDI inexistente, o un `GENERAL` con piezas
- **THEN** el sistema rechaza el registro señalando la ubicación

#### Scenario: Pieza temporal
- **WHEN** se registra un tratamiento en la pieza 85
- **THEN** el sistema lo acepta, porque es un número FDI válido de la dentición temporal

### Requirement: Registro firmado con la credencial del odontólogo

Registrar y anular un tratamiento SHALL exigir capacidad clínica efectiva en la clínica activa a quien lo hace. El
tratamiento y su anulación SHALL guardar quién lo hizo, su nombre, su número COP y su fecha "habilitado hasta" tal
como estaban en ese momento; un cambio posterior de su credencial no SHALL alterarlos.

#### Scenario: Registro con capacidad clínica
- **WHEN** un usuario con credencial vigente y sin retiro registra un tratamiento
- **THEN** el tratamiento guarda su nombre, su número COP y su fecha "habilitado hasta"

#### Scenario: Sin capacidad clínica
- **WHEN** un usuario sin credencial declarada, con la habilitación vencida o con la capacidad retirada intenta registrar o anular un tratamiento
- **THEN** el sistema responde con acceso denegado, indica el motivo y no guarda nada

#### Scenario: Renovar la credencial no reescribe lo registrado
- **WHEN** el odontólogo actualiza su fecha "habilitado hasta" después de registrar un tratamiento
- **THEN** el tratamiento sigue mostrando la credencial con que se registró

### Requirement: Enlace opcional con la nota de consulta

Un tratamiento SHALL poder registrarse enlazado a una nota de consulta del mismo paciente, abierta o sellada, o sin
enlace. El enlace no SHALL modificar la nota. El sistema SHALL permitir consultar los tratamientos enlazados a una
nota, con el mismo acceso que el listado del paciente.

#### Scenario: Registrar desde una nota abierta
- **WHEN** el odontólogo registra un tratamiento enlazado a la nota abierta de la atención en curso
- **THEN** el tratamiento queda enlazado a esa nota y la nota no cambia

#### Scenario: Enlazar a una nota sellada
- **WHEN** se registra un tratamiento enlazado a una nota ya sellada del mismo paciente
- **THEN** el sistema lo guarda enlazado y la nota sigue sellada sin cambios

#### Scenario: Nota de otro paciente
- **WHEN** se intenta enlazar un tratamiento a una nota de otro paciente de la misma clínica
- **THEN** el sistema rechaza el registro señalando la nota

#### Scenario: Nota inexistente o de otra clínica
- **WHEN** se intenta enlazar un tratamiento a una nota que no existe o que es de otra clínica
- **THEN** el sistema rechaza el registro señalando la nota y no guarda nada

#### Scenario: Sin enlace
- **WHEN** se registra un tratamiento sin nota
- **THEN** el sistema lo guarda sin enlace

#### Scenario: Tratamientos de una nota
- **WHEN** un odontólogo habilitado consulta los tratamientos de una nota
- **THEN** el sistema devuelve los enlazados a esa nota, incluidos los anulados distinguidos como tales

### Requirement: Anular un tratamiento con motivo

Solo quien registró un tratamiento SHALL poder anularlo, con un motivo obligatorio de hasta 500 caracteres. La
anulación SHALL registrarse como un asiento propio con el motivo, la firma de quien anula y la fecha y hora, sin
modificar el tratamiento, que sigue visible y se muestra `ANULADO`. Un tratamiento SHALL anularse a lo sumo una vez.

#### Scenario: Anulación por quien lo registró
- **WHEN** el odontólogo que registró un tratamiento lo anula con el motivo "pieza equivocada"
- **THEN** el tratamiento se muestra `ANULADO` con el motivo, quién lo anuló y cuándo, y sus datos siguen visibles

#### Scenario: Sin motivo
- **WHEN** se intenta anular un tratamiento sin motivo o con un motivo en blanco
- **THEN** el sistema rechaza la anulación señalando el motivo

#### Scenario: Otro usuario intenta anular
- **WHEN** un usuario distinto de quien lo registró, aunque sea `ADMIN` y tenga capacidad clínica, intenta anular el tratamiento
- **THEN** el sistema responde con acceso denegado y el tratamiento no cambia

#### Scenario: Anular dos veces
- **WHEN** se intenta anular un tratamiento ya anulado
- **THEN** el sistema rechaza la operación indicando que ya está anulado

#### Scenario: Corregir un error
- **WHEN** el odontólogo registró un tratamiento con el procedimiento equivocado
- **THEN** lo corrige anulándolo y registrando uno nuevo, porque el sistema no ofrece editarlo

### Requirement: Tratamientos inmutables también en la base de datos

Un tratamiento registrado y una anulación SHALL ser inmutables: el sistema no SHALL ofrecer editarlos ni borrarlos,
y la base de datos SHALL rechazar su modificación o borrado aun por una conexión directa con el rol de la aplicación
(`ADR-0014` D4).

#### Scenario: Sin operación de edición
- **WHEN** un cliente intenta modificar o borrar un tratamiento por la API
- **THEN** el sistema no ofrece esa operación y el tratamiento conserva sus datos

#### Scenario: Modificación directa en la base
- **WHEN** una conexión con el rol de la aplicación intenta cambiar el precio, la ubicación o la firma de un tratamiento, o borrar un tratamiento o una anulación
- **THEN** la base de datos rechaza la operación y la fila no cambia

### Requirement: Tratamientos del paciente solo con capacidad clínica

Los tratamientos son dato clínico (`ADR-0016` D2). El sistema SHALL permitir listar los tratamientos de un
paciente, del más reciente al más antiguo por fecha de realización, solo a quien tiene capacidad clínica efectiva
en la clínica activa, y SHALL denegar el acceso a quien no la tiene, con el motivo, sin devolver una lista parcial
(`ADR-0016` D3). Un tratamiento de otra clínica nunca SHALL ser visible.

#### Scenario: Listado del paciente
- **WHEN** un odontólogo habilitado consulta los tratamientos de un paciente
- **THEN** el sistema devuelve todos, del más reciente al más antiguo, con procedimiento, ubicación, precio, firmante, nota enlazada si la hay y estado
- **AND** el total del paciente suma solo los `REGISTRADO`

#### Scenario: Anulados distinguidos
- **WHEN** el paciente tiene un tratamiento anulado
- **THEN** el listado lo muestra marcado como anulado, con su motivo, y no lo suma al total

#### Scenario: Miembro sin capacidad clínica
- **WHEN** un `MEMBER` o un `ADMIN` sin capacidad clínica pide los tratamientos de un paciente, uno solo o los de una nota
- **THEN** el sistema responde con acceso denegado e indica el motivo, sin devolver ningún tratamiento

#### Scenario: Pantalla sin capacidad clínica
- **WHEN** un usuario sin capacidad clínica abre los tratamientos del paciente
- **THEN** ve que no tiene acceso, con el motivo y un acceso para declarar su credencial, y no ve ningún dato de tratamientos

#### Scenario: Paciente sin tratamientos
- **WHEN** un odontólogo habilitado consulta los tratamientos de un paciente que no tiene ninguno
- **THEN** el sistema devuelve una lista vacía

#### Scenario: Tratamiento de otra clínica
- **WHEN** un odontólogo habilitado de la clínica A pide un tratamiento o los tratamientos de un paciente de la clínica B
- **THEN** el sistema responde que no existe

#### Scenario: Cargos en la cuenta del paciente
- **WHEN** un miembro sin capacidad clínica consulta la cuenta de un paciente (`patient-billing`)
- **THEN** ve los cargos sin datos clínicos, y los tratamientos le siguen siendo denegados

### Requirement: Tratamiento realizado desde un ítem del plan

Un tratamiento SHALL poder registrarse enlazado a un ítem pendiente de un plan `ACEPTADO` del mismo paciente, con el
mismo procedimiento que el ítem. La ubicación y el importe se precargan del ítem y SHALL poder ajustarse como en
cualquier registro. Un ítem SHALL tener a lo sumo un tratamiento enlazado sin anular, garantizado también por la base
de datos ante registros simultáneos o directos.

#### Scenario: Realizar un ítem
- **WHEN** el odontólogo realiza el ítem "Obturación simple, pieza 16, S/ 70.00" de un plan aceptado
- **THEN** el tratamiento se registra enlazado al ítem con su procedimiento, su ubicación y 70.00

#### Scenario: Ítem ya realizado
- **WHEN** se intenta registrar un segundo tratamiento enlazado a un ítem que ya tiene uno sin anular
- **THEN** el sistema rechaza el registro indicando que el ítem ya está realizado

#### Scenario: Realizar de nuevo tras anular
- **WHEN** se anuló el tratamiento de un ítem y se registra otro enlazado a ese ítem
- **THEN** el sistema lo acepta y el ítem vuelve a estar realizado

#### Scenario: Ítem de un plan no aceptado o de otro paciente
- **WHEN** se intenta enlazar un tratamiento a un ítem de un plan en `BORRADOR`, `PRESENTADO`, cerrado o de otro paciente
- **THEN** el sistema rechaza el registro señalando el ítem

#### Scenario: Otro procedimiento
- **WHEN** se intenta registrar enlazado a un ítem de "Obturación simple" un tratamiento de "Profilaxis"
- **THEN** el sistema rechaza el registro indicando que el procedimiento no coincide con el del ítem

#### Scenario: Dos registros simultáneos del mismo ítem
- **WHEN** dos usuarios realizan a la vez el mismo ítem pendiente
- **THEN** solo uno queda enlazado y el otro recibe el rechazo por ítem ya realizado

#### Scenario: Ubicación e importe ajustados
- **WHEN** el odontólogo realiza el ítem "Obturación simple, pieza 16, S/ 70.00" registrándolo en la pieza 17 por S/ 60.00
- **THEN** el tratamiento queda enlazado al ítem con la pieza 17 y 60.00, y el ítem se muestra realizado

#### Scenario: Inserción directa en la base
- **WHEN** una conexión con el rol de la aplicación inserta un segundo tratamiento sin anular enlazado al mismo ítem
- **THEN** la base de datos rechaza la inserción

#### Scenario: Inserción directa con un ítem de otro paciente
- **WHEN** una conexión con el rol de la aplicación inserta un tratamiento del paciente B enlazado a un ítem del plan del paciente A de la misma clínica
- **THEN** la base de datos rechaza la inserción
