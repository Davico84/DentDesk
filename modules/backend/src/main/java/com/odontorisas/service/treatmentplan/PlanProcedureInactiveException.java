package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Procedimiento desactivado: no se agrega a un presupuesto (409, mismo errorType que el registro). */
public class PlanProcedureInactiveException extends BusinessException {

    public PlanProcedureInactiveException() {
        super("El procedimiento está desactivado en el tarifario.", HttpStatus.CONFLICT, "procedure-inactive");
    }
}
