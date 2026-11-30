package com.odontorisas.common;

/**
 * Dónde se aplicó un tratamiento (add-treatments design.md D1): en la boca en general, en una pieza (con
 * superficies opcionales) o en un rango de dos o más piezas. No es {@link LocationKind}, que localiza hallazgos del
 * odontograma con cinco formas distintas.
 */
public enum TreatmentLocationKind {
    GENERAL,
    TOOTH,
    TOOTH_RANGE
}
