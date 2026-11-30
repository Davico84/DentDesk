package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Procedimiento inexistente o de otra clínica (404): no se distinguen (add-treatments). */
public class ProcedureNotFoundException extends BusinessException {

    public ProcedureNotFoundException() {
        super("El procedimiento no existe.", HttpStatus.NOT_FOUND, "procedure-not-found");
    }
}
