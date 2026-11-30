package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Ya hay un procedimiento con ese código en la clínica, sin distinguir mayúsculas (409). */
public class ProcedureCodeTakenException extends BusinessException {

    public ProcedureCodeTakenException() {
        super("Ya existe un procedimiento con ese código en el tarifario.", HttpStatus.CONFLICT, "procedure-code-taken");
    }
}
