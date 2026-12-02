## ADDED Requirements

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
