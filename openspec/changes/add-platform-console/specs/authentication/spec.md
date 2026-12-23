# Spec Delta: authentication

## ADDED Requirements

### Requirement: Sesión renovable de plataforma
El sistema SHALL emitir, al iniciar sesión un administrador de plataforma, un token de refresco de plataforma en una cookie `HttpOnly` propia, distinta por nombre y por path de la cookie de la clínica. La sesión de plataforma SHALL durar 8 horas desde ese inicio de sesión, y renovarla SHALL NOT extender ese plazo.

#### Scenario: Login de plataforma emite la cookie de refresco
- **WHEN** un administrador de plataforma activo inicia sesión con sus datos correctos
- **THEN** el sistema devuelve un token de acceso de plataforma
- **AND** pone la cookie de refresco de plataforma, que vence 8 horas después

#### Scenario: Login de plataforma rechazado
- **WHEN** alguien intenta iniciar sesión en la plataforma con datos incorrectos, sin ser administrador de plataforma o con la cuenta bloqueada
- **THEN** el sistema responde que no puede iniciar sesión, sin decir cuál de las tres causas fue
- **AND** no pone ninguna cookie de refresco

#### Scenario: La renovación no alarga la sesión
- **WHEN** un administrador de plataforma renueva su sesión 7 horas después de iniciarla
- **THEN** el nuevo token de refresco vence a las 8 horas del inicio de sesión original, no 8 horas después de la renovación

### Requirement: Renovación de la sesión de plataforma
El sistema SHALL renovar el token de acceso de plataforma con el token de refresco de plataforma vigente, rotándolo en cada renovación. La renovación SHALL comprobar que la identidad siga activa y siga siendo administradora de plataforma, y rechazarse si no lo es o si el token venció, fue revocado o ya se usó.

#### Scenario: Renovación correcta
- **WHEN** el token de acceso de plataforma expiró y el de refresco de plataforma sigue vigente
- **THEN** el sistema emite un nuevo token de acceso de plataforma y rota la cookie de refresco

#### Scenario: La sesión de plataforma llegó a las 8 horas
- **WHEN** se intenta renovar con un token de refresco de plataforma emitido hace más de 8 horas desde el inicio de sesión
- **THEN** el sistema rechaza la renovación y borra la cookie de refresco de plataforma

#### Scenario: La cuenta dejó de ser administradora de plataforma
- **WHEN** se renueva la sesión después de que la identidad dejó de estar activa o dejó de ser administradora de plataforma
- **THEN** el sistema rechaza la renovación y no emite un token de acceso

#### Scenario: Token de refresco ya usado
- **WHEN** se intenta renovar con un token de refresco de plataforma que ya se rotó
- **THEN** el sistema rechaza la renovación

#### Scenario: Token que vence en ese mismo instante
- **WHEN** se intenta renovar con un token de refresco de plataforma cuyo vencimiento es exactamente el momento de la renovación
- **THEN** el sistema lo trata como vencido y rechaza la renovación

### Requirement: Cierre de la sesión de plataforma
El sistema SHALL permitir al administrador de plataforma cerrar su sesión, revocando su token de refresco de plataforma y borrando la cookie. Cerrar la sesión de plataforma SHALL NOT cerrar una sesión de clínica abierta en el mismo navegador.

#### Scenario: Logout de plataforma
- **WHEN** el administrador de plataforma cierra sesión
- **THEN** el sistema revoca su token de refresco de plataforma y borra la cookie
- **AND** una renovación posterior con ese token se rechaza

#### Scenario: La sesión de clínica sigue abierta
- **WHEN** en el mismo navegador hay una sesión de clínica y otra de plataforma, y se cierra la de plataforma
- **THEN** la sesión de clínica sigue vigente y se puede renovar

### Requirement: Sesiones de clínica y de plataforma separadas
El sistema SHALL distinguir el tipo de cada token de refresco. Un token de refresco de un tipo SHALL NOT ser aceptado por los endpoints de renovación ni de cierre de sesión del otro tipo: los de la clínica solo aceptan tokens de clínica, y los de la plataforma solo tokens de plataforma. La revocación global al cambiar la contraseña no es un cierre por token y alcanza a los dos tipos.

#### Scenario: Refresco de clínica usado en la plataforma
- **WHEN** se llama a la renovación de plataforma presentando un token de refresco de clínica válido
- **THEN** el sistema rechaza la renovación y no emite un token de plataforma

#### Scenario: Refresco de plataforma usado en la clínica
- **WHEN** se llama a la renovación de clínica presentando un token de refresco de plataforma válido
- **THEN** el sistema rechaza la renovación y no emite un token de clínica

#### Scenario: Logout de clínica con un token de plataforma
- **WHEN** se llama al cierre de sesión de clínica presentando un token de refresco de plataforma válido
- **THEN** el token de plataforma sigue vigente y se puede renovar

#### Scenario: Logout de plataforma con un token de clínica
- **WHEN** se llama al cierre de sesión de plataforma presentando un token de refresco de clínica válido
- **THEN** el token de clínica sigue vigente y se puede renovar

#### Scenario: Las dos sesiones conviven
- **WHEN** en el mismo navegador se inicia sesión primero en una clínica y después en la plataforma
- **THEN** cada sesión se renueva con su propia cookie, sin invalidar la otra

### Requirement: El cambio de contraseña cierra también la sesión de plataforma
Cuando una identidad que además es administradora de plataforma cambia su contraseña desde una clínica, el sistema SHALL cerrar también sus sesiones de plataforma, igual que cierra sus otras sesiones de clínica. La sesión de clínica desde la que hizo el cambio SHALL seguir abierta.

#### Scenario: Cambio de contraseña con la consola abierta
- **WHEN** una identidad con una sesión de plataforma abierta cambia su contraseña desde su sesión de clínica
- **THEN** la sesión de plataforma no puede renovarse y la consola vuelve a `/platform/login` al vencer su acceso
- **AND** la sesión de clínica desde la que cambió la contraseña sigue abierta
