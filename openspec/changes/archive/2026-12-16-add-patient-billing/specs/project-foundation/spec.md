## MODIFIED Requirements

### Requirement: Sin colores literales en componentes
Los componentes y hooks del frontend MUST NOT contener colores literales (hex, `rgb()`, `hsl()`): cambiar un color SHALL requerir editar solo `globals.css`. Solo se exceptúan, en una lista explícita y justificada, los colores normativos o deliberadamente fijos del odontograma y de la constancia en PDF, los colores de marca de los presets (datos) y el generador del tema de cada clínica, que produce los tokens.

#### Scenario: Sin colores literales fuera de las excepciones
- **WHEN** se inspeccionan los archivos `.ts`/`.tsx` de `src/`, excepto el cliente generado, los tests y la lista de excepciones
- **THEN** ninguno contiene colores literales (hex, `rgb()`/`rgba()`, `hsl()`/`hsla()`)

#### Scenario: La lista de excepciones no esconde archivos que ya no las necesitan
- **WHEN** un archivo de la lista de excepciones deja de contener colores literales
- **THEN** la verificación falla y pide sacarlo de la lista

#### Scenario: Los colores del login no cambian con el tema de la clínica
- **WHEN** una organización aplica su color de marca y se muestra la pantalla de inicio de sesión
- **THEN** el botón de ingreso y los acentos del login usan los tokens de marca del producto, con los mismos valores que antes de la migración en modo claro y en modo oscuro
