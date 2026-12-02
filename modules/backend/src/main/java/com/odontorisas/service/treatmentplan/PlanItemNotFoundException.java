package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Ítem inexistente o de otro plan (404). */
public class PlanItemNotFoundException extends BusinessException {

    public PlanItemNotFoundException() {
        super("El ítem del plan no existe.", HttpStatus.NOT_FOUND, "treatment-plan-item-not-found");
    }
}
