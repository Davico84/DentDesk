package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Procedimiento desactivado del tarifario: no se registran tratamientos con él (409). */
public class ProcedureInactiveException extends BusinessException {

    public ProcedureInactiveException() {
        super("El procedimiento está desactivado en el tarifario.", HttpStatus.CONFLICT, "procedure-inactive");
    }
}
