## ADDED Requirements

### Requirement: Presupuesto imprimible

El sistema SHALL ofrecer imprimir el presupuesto de un plan cuyo presupuesto fue presentado (`PRESENTADO`, `ACEPTADO`,
`FINALIZADO` o `ABANDONADO`) y SHALL NOT ofrecerlo en un plan `BORRADOR` ni `ANULADO`. Imprimir SHALL NOT cambiar el
estado del plan ni registrar nada. Solo puede imprimir quien puede ver los planes del paciente.

#### Scenario: Plan presentado
- **WHEN** un odontólogo habilitado abre el plan presentado de un paciente
- **THEN** el sistema ofrece "Imprimir presupuesto" y, al usarlo, muestra el documento listo para el diálogo de impresión del navegador, sin la navegación de la aplicación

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
