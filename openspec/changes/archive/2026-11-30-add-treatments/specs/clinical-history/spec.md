## MODIFIED Requirements

### Requirement: Nota abierta editable y descartable solo vacía

Mientras la nota esté `ABIERTA`, el sistema SHALL permitir editar sus campos, diagnósticos, antecedentes y hallazgos atendidos en varias sesiones. El sistema SHALL permitir **descartar** una nota abierta solo si no tiene contenido, diagnósticos, antecedentes, hallazgos atendidos ni tratamientos enlazados; con contenido, la nota NO SHALL poder descartarse.

#### Scenario: Retomar y editar una nota abierta
- **WHEN** un usuario reabre una nota `ABIERTA` y modifica un campo
- **THEN** el sistema guarda el cambio y la mantiene `ABIERTA`

#### Scenario: Descartar una nota abierta vacía
- **WHEN** un usuario descarta una nota `ABIERTA` sin contenido, sin diagnósticos, sin antecedentes, sin hallazgos atendidos y sin tratamientos enlazados
- **THEN** el sistema la elimina y el paciente puede abrir otra

#### Scenario: Rechazar el descarte de una nota con contenido
- **WHEN** un usuario intenta descartar una nota `ABIERTA` que tiene algún campo, diagnóstico, antecedente o hallazgo atendido registrado
- **THEN** el sistema rechaza la operación y conserva la nota

#### Scenario: Rechazar el descarte de una nota con tratamientos enlazados
- **WHEN** un usuario intenta descartar una nota `ABIERTA` vacía en sus campos pero con un tratamiento registrado y enlazado a ella, aunque esté anulado
- **THEN** el sistema rechaza la operación, conserva la nota y el tratamiento sigue enlazado
