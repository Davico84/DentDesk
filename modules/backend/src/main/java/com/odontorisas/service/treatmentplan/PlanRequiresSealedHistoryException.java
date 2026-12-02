package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Crear un plan exige la Historia Clínica sellada (ADR-0006; 409, mismo errorType que la nota). */
public class PlanRequiresSealedHistoryException extends BusinessException {

    public PlanRequiresSealedHistoryException() {
        super("Primero debe completarse la Historia Clínica del paciente.", HttpStatus.CONFLICT, "clinical-history-not-completed");
    }
}
