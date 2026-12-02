package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El ítem no es de un plan aceptado del paciente (409). */
public class PlanItemNotRealizableException extends BusinessException {

    public PlanItemNotRealizableException() {
        super("El ítem no es de un plan aceptado de este paciente.", HttpStatus.CONFLICT, "treatment-plan-item-not-realizable");
    }
}
