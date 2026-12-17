## ADDED Requirements

### Requirement: Accesos y acciones de la ficha del paciente
La ficha del paciente SHALL ofrecer sus seis módulos (Historia Clínica, Consultas, Odontograma, Plan, Tratamientos y Cuenta, en ese orden) como accesos de igual forma y tamaño, con su ícono y su nombre visibles, en filas siempre completas. Las acciones sobre la ficha SHALL verse en la tarjeta de identidad, separadas de los módulos: Editar y Dar de baja si el paciente está activo; Editar y Reactivar si está dado de baja.

#### Scenario: Módulos con poco ancho
- **WHEN** el ancho disponible para la ficha (sin barra lateral ni márgenes) es menor de 576 px, como en cualquier celular
- **THEN** los seis módulos se muestran en tres filas de dos, sin huecos y sin desplazamiento lateral de la página
- **AND** cada uno muestra su ícono y su nombre completo, y mide al menos 44 px de alto

#### Scenario: Módulos con ancho medio
- **WHEN** el ancho disponible para la ficha está entre 576 px y 895 px
- **THEN** los seis módulos se muestran en dos filas de tres

#### Scenario: Módulos con ancho amplio
- **WHEN** el ancho disponible para la ficha es de 896 px o más (por ejemplo, una pantalla de 1280 px con la barra lateral expandida o contraída)
- **THEN** los seis módulos se muestran en una sola fila, con la misma forma que con poco ancho

#### Scenario: Cada módulo lleva a su página
- **WHEN** se elige uno de los seis módulos
- **THEN** se abre la página de ese módulo para ese mismo paciente

#### Scenario: Volver al listado desde las migas
- **WHEN** se llega a la ficha desde un listado filtrado y se elige "Pacientes" en las migas
- **THEN** se vuelve al listado con la misma búsqueda y página

#### Scenario: Acciones de un paciente activo
- **WHEN** se abre la ficha de un paciente activo
- **THEN** se ven "Editar" y "Dar de baja" en la tarjeta de identidad
- **AND** "Reactivar" no se ofrece

#### Scenario: Dar de baja sigue pidiendo confirmación
- **WHEN** se elige "Dar de baja" y se cancela la confirmación (botón o Escape)
- **THEN** el paciente sigue activo
- **AND** el foco vuelve al botón "Dar de baja", que sigue habilitado

#### Scenario: Falla al dar de baja
- **WHEN** se confirma la baja y el servidor la rechaza o la conexión falla
- **THEN** se muestra un mensaje de error y la confirmación sigue abierta, sin quedar en espera, con el foco dentro de ella para reintentar o cancelar
- **AND** el paciente sigue activo

#### Scenario: Paciente dado de baja
- **WHEN** se abre la ficha de un paciente dado de baja, o se acaba de confirmar su baja
- **THEN** se ven "Editar" y "Reactivar" en la tarjeta de identidad
- **AND** "Dar de baja" no se ofrece
- **AND** si se acaba de confirmar la baja, el foco queda en "Reactivar"

#### Scenario: Nombre largo del paciente
- **WHEN** el nombre del paciente no entra en una línea
- **THEN** se parte en varias líneas sin solaparse con el estado, la edad ni las acciones

#### Scenario: Nombres accesibles
- **WHEN** un lector de pantalla recorre la ficha
- **THEN** los módulos se anuncian como un grupo de navegación llamado "Módulos del paciente"
- **AND** las migas se anuncian como navegación de ubicación, con "Ficha del paciente" como página actual

### Requirement: Presentación de los datos de la ficha
La ficha SHALL mostrar los datos del paciente agrupados (datos personales, contacto, responsable si lo hay, contacto de emergencia y anamnesis), cada grupo con su título. Un dato vacío SHALL leerse "No registrado" y la fecha de nacimiento SHALL mostrarse con el mes en palabras. La anamnesis congelada SHALL indicarse como de solo lectura y ofrecer ir a las consultas, donde se registra lo nuevo.

#### Scenario: Datos agrupados en pares
- **WHEN** se abre la ficha en escritorio de un paciente con responsable
- **THEN** datos personales y contacto se ven lado a lado, y responsable y contacto de emergencia también
- **AND** en el celular cada par se ve uno bajo otro

#### Scenario: Paciente sin responsable
- **WHEN** se abre la ficha de un paciente sin responsable registrado
- **THEN** no se muestra el grupo de responsable y el contacto de emergencia se ve solo

#### Scenario: Dato vacío
- **WHEN** el paciente no tiene registrado un dato (por ejemplo, el correo, la fecha de nacimiento o una lista de anamnesis vacía)
- **THEN** ese dato se lee "No registrado"

#### Scenario: Fecha de nacimiento legible
- **WHEN** el paciente nació el 2019-01-19
- **THEN** la ficha muestra "19 de enero de 2019"

#### Scenario: Orden del contacto de emergencia
- **WHEN** se muestra el contacto de emergencia
- **THEN** sus datos aparecen en el orden nombre, parentesco y teléfono

#### Scenario: Anamnesis congelada
- **WHEN** el paciente ya tiene Historia Clínica y su anamnesis de alta quedó congelada
- **THEN** el grupo se titula "Anamnesis al dar de alta" y se marca "Solo lectura"
- **AND** ofrece "Ir a Consultas", que abre las consultas de ese paciente

#### Scenario: Anamnesis todavía editable
- **WHEN** el paciente aún no tiene Historia Clínica
- **THEN** el grupo se titula "Anamnesis", sin la marca de solo lectura ni "Ir a Consultas"

#### Scenario: Teléfono compartido
- **WHEN** el teléfono del paciente también está registrado a nombre de otro paciente de la clínica
- **THEN** la ficha sigue mostrando el aviso no bloqueante junto a los datos de contacto
