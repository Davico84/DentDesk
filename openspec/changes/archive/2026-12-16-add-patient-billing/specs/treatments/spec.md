## MODIFIED Requirements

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
