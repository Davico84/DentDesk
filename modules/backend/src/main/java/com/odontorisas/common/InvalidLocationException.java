package com.odontorisas.common;

/**
 * Ubicación en la boca incoherente ({@link TreatmentLocation#validated()}): se responde como un error de validación,
 * con el campo, igual que uno de Bean Validation (add-treatment-plans design.md D5). Vive en {@code common} porque la
 * usan tratamientos y planes; el handler la traduce a 400.
 */
public class InvalidLocationException extends FieldValidationException {

    public InvalidLocationException(String field, String message) {
        super(field, message);
    }
}
