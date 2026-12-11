# ADR-0023: Para cobrar, el tratamiento se proyecta sin datos clínicos

- **Estado:** Aceptado (decisión); **pendiente de implementar** en `add-patient-billing`
- **Fecha:** 2026-12-11
- **Decisores:** David Velarde Alvarado
- **Relacionado:** acota [`ADR-0016`](0016-responsabilidad-clinica.md) **D2** y **D3** · [`ADR-0021`](0021-limites-entre-modulos.md) (límites entre módulos)
- **Fuente normativa:** ninguna nueva. Afecta la fila *Secreto profesional* de [`regulatory-matrix.md`](../compliance/regulatory-matrix.md) (COP arts. 74–77), que sigue 🚧. Este ADR **no** afirma que mostrar el nombre del procedimiento a la recepción cumpla esos artículos: no se verificó contra el texto oficial (ver Consecuencias).

## Contexto

`ADR-0016` D2 clasifica los **cobros** como dato administrativo, visible para todo el personal, y los tratamientos quedaron como dato clínico: leerlos sin capacidad clínica responde `403` (D3). Las dos reglas chocan al cobrar: la deuda sale de los tratamientos realizados, y quien cobra suele ser la recepción, que no tiene capacidad clínica. Sin decir qué se está cobrando, no puede explicarle la cuenta al paciente.

## Decisión

### D1 — El cargo es un recurso administrativo propio, con una lista cerrada de datos

De un tratamiento, la cuenta muestra **solo**: fecha de realización, nombre y código del procedimiento, precio, nombre de quien lo firmó y si está anulado. Queda fuera todo lo demás: pieza y superficies, observación, nota de consulta, COP y motivo de la anulación. Lo que no está en la lista no se expone; agregar un dato exige un ADR.

### D2 — El recorte se hace en la consulta, no después

La consulta selecciona únicamente esas columnas. No se carga el tratamiento para luego ocultar campos: un campo nuevo del tratamiento no puede filtrarse por olvido. **No contradice `ADR-0016` D3**: ahí se rechaza devolver el recurso *clínico* recortado, porque el cliente no distingue "no hay" de "no te dejo ver". El recurso clínico se sigue denegando entero; el cargo es otro recurso, completo en sus propios términos y **igual para todos**, tengan o no capacidad clínica.

### D3 — Lo que sale de la clínica no nombra tratamientos

Ni el recibo ni el mensaje que lo acompaña mencionan procedimientos: viajan a un teléfono que puede ser compartido.

## Consecuencias

- ✅ La recepción cobra y explica la cuenta sin acceso a la historia clínica.
- ✅ El criterio sirve a todo cobro futuro (comprobantes, reportes de ingresos).
- ⚠️ **El nombre del procedimiento revela algo clínico** ("Endodoncia" implica una pulpa afectada). Se acepta a sabiendas y solo dentro de la clínica. Hueco documentado: falta contrastarlo con los arts. 74–77 del COP antes del primer paciente real.
- ⚠️ Un tarifario con nombres muy descriptivos ("Exodoncia pieza 16") filtra lo que esta lista deja fuera. Los nombres los elige la clínica; no se puede impedir por código.
- Agregado, invariantes y arquitectura: los del dueño del dato no cambian. `treatments` sigue siendo el dueño; el cobro solo lee.

## Alternativas descartadas

- **Abrir la lectura de tratamientos a todo el personal** — daría a la recepción pieza, notas y motivos: deroga `ADR-0016` D3 en vez de acotarlo.
- **Mostrar el código sin el nombre** — el código es opcional en el tarifario, y quien cobra no podría explicar el cargo.
- **Mostrar solo fecha y monto** — protege más, pero el paciente pregunta qué está pagando y la recepción tendría que ir a preguntarle al odontólogo.
- **Exigir capacidad clínica para ver la cuenta** — deja sin cobrar justo a quien cobra.
- **Guardar un cargo copiado del tratamiento** — duplica el dato y obliga a sincronizar cada anulación.
