package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Un dato del registro o de la anulación que solo el servicio puede validar (ubicación, fecha en la zona de la
 * clínica, procedimiento o nota inexistentes). Se responde como un error de validación de Bean Validation, con el
 * campo, para que el cliente lo marque igual (add-treatments design.md D7).
 */
public class InvalidTreatmentException extends BusinessException {

    private final String field;

    public InvalidTreatmentException(String field, String message) {
        super(message, HttpStatus.BAD_REQUEST, "validation-error");
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
