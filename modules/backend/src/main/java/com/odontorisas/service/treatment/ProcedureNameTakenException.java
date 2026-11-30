package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Ya hay un procedimiento con ese nombre en la clínica, sin distinguir mayúsculas (409). */
public class ProcedureNameTakenException extends BusinessException {

    public ProcedureNameTakenException() {
        super("Ya existe un procedimiento con ese nombre en el tarifario.", HttpStatus.CONFLICT, "procedure-name-taken");
    }
}
