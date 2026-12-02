package com.odontorisas.common;

/**
 * Un dato que solo el servicio puede validar, con el campo al que se refiere: el handler lo responde como un error de
 * Bean Validation (400, extensión {@code errors}), así el cliente lo marca junto al campo. Vive en {@code common} para
 * que lo usen varios dominios sin depender uno del otro (add-treatment-plans design.md D5).
 */
public class FieldValidationException extends RuntimeException {

    private final String field;

    public FieldValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
