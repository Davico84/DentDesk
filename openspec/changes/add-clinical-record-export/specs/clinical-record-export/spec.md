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

#### Scenario: Paciente dado de baja
- **WHEN** el administrador pide la copia de un paciente dado de baja
- **THEN** la copia se emite igual: la historia se conserva aunque el paciente ya no se atienda

### Requirement: Registro de cada emisión
El sistema SHALL registrar cada copia emitida con la clínica, el paciente, quién la emitió y cuándo, antes de mostrarla. La fecha y hora de emisión impresas SHALL ser las del registro. Si el registro falla, el documento SHALL NOT mostrarse.

#### Scenario: Emisión registrada
- **WHEN** el administrador abre la copia de un paciente
- **THEN** queda registrada una emisión con la clínica, el paciente, el administrador y el momento
- **AND** el pie del documento muestra ese momento

#### Scenario: Cada apertura es una emisión
- **WHEN** el administrador abre la copia del mismo paciente dos veces
- **THEN** quedan dos emisiones registradas

#### Scenario: Falla el registro
- **WHEN** el registro de la emisión falla por un error del servidor o de conexión
- **THEN** el documento no se muestra y la página ofrece reintentar

### Requirement: El registro de emisiones no se altera
El registro de emisiones SHALL ser de solo inserción: nadie SHALL poder modificarlo, borrarlo ni vaciarlo, tampoco el dueño de las tablas, y cada clínica SHALL ver solo sus emisiones. Esto MUST sostenerse también en la base de datos.

#### Scenario: Intento de alterar el registro
- **WHEN** alguien intenta actualizar, borrar o vaciar (`TRUNCATE`) el registro de emisiones en la base
- **THEN** la base lo rechaza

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
- **WHEN** el paciente todavía no tiene notas de consulta selladas
- **THEN** la sección de notas dice que no hay notas selladas, en lugar de desaparecer

### Requirement: Solo lo sellado, con lo anulado y lo corregido a la vista
La copia SHALL incluir solo registros sellados o firmados: la historia inicial en borrador, el odontograma sin sellar y las notas abiertas SHALL NOT aparecer. Los tratamientos anulados SHALL aparecer marcados con su motivo, y las correcciones de una nota SHALL aparecer junto al texto que corrigen, sin reemplazarlo.

#### Scenario: Historia en borrador
- **WHEN** la historia clínica inicial del paciente sigue en borrador
- **THEN** la sección de la historia inicial dice que todavía no está sellada y no muestra su contenido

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
