# Spec Delta: clinical-record-export

## Purpose

Entregar la historia clínica fuera del sistema: la copia de la historia de un paciente que la clínica debe dar en 5
días (NTS 139 5.3.3 r), con un registro de cada emisión, y más adelante el expediente completo para devolver al cerrar.

## ADDED Requirements

### Requirement: Copia de la historia clínica imprimible
El sistema SHALL ofrecer la copia de la historia clínica de un paciente como documento imprimible, en su propia página fuera del marco de la app, con una barra para imprimir y volver que no sale en el papel. El documento SHALL imprimirse negro sobre blanco aunque la app esté en modo oscuro.

#### Scenario: Abrir la copia
- **WHEN** el administrador elige "Copia de la historia" en la ficha del paciente
- **THEN** se abre el documento de la copia de ese paciente, en la misma pestaña, con "Imprimir" y "Volver"

#### Scenario: Imprimir
- **WHEN** el administrador elige "Imprimir"
- **THEN** se abre el diálogo de impresión del navegador y el papel no incluye la barra ni la navegación de la app

#### Scenario: Modo oscuro
- **WHEN** la app está en modo oscuro y se imprime la copia
- **THEN** el papel sale con texto negro sobre fondo blanco

#### Scenario: Volver
- **WHEN** el administrador elige "Volver"
- **THEN** regresa a la ficha del paciente

### Requirement: Solo el administrador emite la copia
El sistema SHALL permitir emitir la copia solo al `ADMIN` de la clínica del paciente. La acción SHALL mostrarse solo a ese rol, y el servidor SHALL rechazar la emisión pedida por cualquier otro.

#### Scenario: Miembro sin la acción
- **WHEN** un `MEMBER` abre la ficha de un paciente
- **THEN** no ve "Copia de la historia"

#### Scenario: Miembro que abre la dirección de la copia
- **WHEN** un `MEMBER` abre a mano la dirección del documento de la copia
- **THEN** ve un aviso de acceso denegado y no se muestra ni se registra ninguna copia

#### Scenario: Servidor rechaza a un miembro
- **WHEN** un `MEMBER` pide al servidor registrar la emisión de una copia
- **THEN** el servidor responde acceso denegado y no registra nada

#### Scenario: Paciente de otra clínica
- **WHEN** el administrador de la clínica A pide la copia de un paciente de la clínica B
- **THEN** el servidor responde que el paciente no existe y no registra nada

#### Scenario: Administrador sin capacidad clínica
- **WHEN** un administrador sin colegiatura registrada emite la copia de un paciente con tratamientos
- **THEN** la copia incluye esos tratamientos, aunque fuera de la copia no pueda consultarlos

#### Scenario: Paciente dado de baja
- **WHEN** el administrador pide la copia de un paciente dado de baja
- **THEN** la copia se emite igual: la historia se conserva aunque el paciente ya no se atienda

### Requirement: Registro de cada emisión
El sistema SHALL registrar cada copia emitida con la clínica, el paciente, quién la emitió, su nombre en ese momento y cuándo, antes de mostrarla. La fecha, la hora y el nombre impresos SHALL ser los del registro. Si el registro falla, el documento SHALL NOT mostrarse.

#### Scenario: Emisión registrada
- **WHEN** el administrador abre la copia de un paciente
- **THEN** queda registrada una emisión con la clínica, el paciente, el administrador y el momento
- **AND** el pie del documento muestra ese momento

#### Scenario: El emisor cambia de nombre
- **WHEN** el administrador que emitió una copia corrige después su nombre
- **THEN** la emisión registrada conserva el nombre que tenía al emitirla

#### Scenario: Cada apertura es una emisión
- **WHEN** el administrador abre la copia del mismo paciente dos veces
- **THEN** quedan dos emisiones registradas

#### Scenario: Falla el registro
- **WHEN** el registro de la emisión falla por un error del servidor o de conexión
- **THEN** el documento no se muestra y la página ofrece reintentar

#### Scenario: Falla la lectura de tratamientos al registrar
- **WHEN** al registrar la emisión falla la lectura de los tratamientos del paciente
- **THEN** no queda ninguna emisión registrada, el documento no se muestra y la página ofrece reintentar

#### Scenario: Falla la carga de una sección después de registrar
- **WHEN** la emisión quedó registrada pero no se pudo cargar otra sección (historia, odontograma, notas o antecedentes)
- **THEN** el documento no se muestra incompleto: la página dice que no se pudo cargar y ofrece reintentar
- **AND** la emisión ya registrada se conserva y el reintento registra una nueva

### Requirement: El registro de emisiones no se altera
El registro de emisiones SHALL ser de solo inserción para la aplicación: nadie SHALL poder modificarlo ni vaciarlo, y ninguna emisión SHALL borrarse antes de cumplir 2 años, tampoco por el dueño de las tablas. Cada clínica SHALL ver solo sus emisiones. Esto MUST sostenerse también en la base de datos.

#### Scenario: Intento de alterar el registro
- **WHEN** alguien intenta actualizar o vaciar (`TRUNCATE`) el registro de emisiones en la base
- **THEN** la base lo rechaza

#### Scenario: Borrar una emisión reciente
- **WHEN** alguien intenta borrar en la base una emisión de menos de 2 años
- **THEN** la base lo rechaza

#### Scenario: Emisión que ya cumplió 2 años
- **WHEN** el dueño de las tablas borra una emisión que cumplió 2 años, justo en el límite o después
- **THEN** la base lo permite

#### Scenario: La aplicación no borra
- **WHEN** la aplicación intenta borrar una emisión, de cualquier antigüedad
- **THEN** la base lo rechaza por falta de permiso

#### Scenario: Emisiones de otra clínica
- **WHEN** en el contexto de la clínica A se lee el registro de emisiones sin filtrar por clínica
- **THEN** la base devuelve solo las de la clínica A

### Requirement: Contenido de la copia
La copia SHALL incluir, en este orden: la filiación del paciente, sus antecedentes vigentes, la historia clínica inicial sellada, el odontograma sellado, las notas de consulta selladas de la más antigua a la más reciente y los tratamientos realizados. SHALL NOT incluir el plan de tratamiento, la cuenta ni los pagos del paciente.

#### Scenario: Paciente con todo registrado
- **WHEN** el paciente tiene historia inicial y odontograma sellados, dos notas selladas y tres tratamientos
- **THEN** la copia muestra las seis secciones en ese orden, con las dos notas de la más antigua a la más reciente

#### Scenario: Sin plan ni pagos
- **WHEN** el paciente tiene un plan de tratamiento y pagos registrados
- **THEN** la copia no muestra el plan, los montos ni los pagos

#### Scenario: Sección sin registros
- **WHEN** el paciente todavía no tiene notas de consulta selladas, ni tratamientos, ni antecedentes vigentes
- **THEN** cada una de esas secciones dice que no hay registros, en lugar de desaparecer

#### Scenario: Odontograma sin sellar
- **WHEN** el odontograma del paciente existe pero no está sellado, o todavía no existe
- **THEN** la sección del odontograma dice que no hay un odontograma sellado y no muestra hallazgos

### Requirement: Solo lo sellado, con lo anulado y lo corregido a la vista
La historia inicial, el odontograma y las notas SHALL aparecer solo sellados: en borrador, sin sellar o abiertos SHALL NOT aparecer. Los tratamientos, que nacen firmados, SHALL aparecer todos: los anulados, marcados con su motivo. Las correcciones de una nota SHALL aparecer junto al texto que corrigen, sin reemplazarlo.

#### Scenario: Historia en borrador o inexistente
- **WHEN** la historia clínica inicial del paciente sigue en borrador, o todavía no se abrió
- **THEN** la sección de la historia inicial dice que no hay una historia inicial sellada y no muestra contenido

#### Scenario: Nota abierta
- **WHEN** el paciente tiene una nota sellada y otra abierta
- **THEN** la copia muestra solo la sellada

#### Scenario: Tratamiento anulado
- **WHEN** uno de los tratamientos del paciente fue anulado
- **THEN** aparece marcado como anulado, con el motivo de la anulación

#### Scenario: Nota con una corrección
- **WHEN** una nota sellada tiene una corrección de un error material
- **THEN** la copia muestra el texto original y, junto a él, la corrección con su motivo y su fecha

### Requirement: Identificación y firmas en la copia
La copia SHALL mostrar el nombre de la clínica, los datos que identifican al paciente y, en cada documento sellado, quién lo firmó con la colegiatura registrada al firmar, cuando existe. Cada página SHALL indicar la fecha de emisión y quién la emitió.

#### Scenario: Documento firmado con colegiatura
- **WHEN** una nota fue sellada por un profesional con su colegiatura registrada
- **THEN** la copia muestra su nombre y su número de colegiatura junto a la nota

#### Scenario: Firmado antes del registro de credenciales
- **WHEN** un documento se selló antes de que existiera el registro de credenciales
- **THEN** la copia muestra quién lo firmó e indica que se firmó antes del registro de credenciales

#### Scenario: Pie de cada página
- **WHEN** se imprime una copia de varias páginas
- **THEN** cada página indica la fecha y hora de emisión y el nombre de quien la emitió
