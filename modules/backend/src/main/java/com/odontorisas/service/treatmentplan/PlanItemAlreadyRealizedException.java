package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El ítem ya tiene un tratamiento sin anular (409). */
public class PlanItemAlreadyRealizedException extends BusinessException {

    public PlanItemAlreadyRealizedException() {
        super("El ítem ya está realizado.", HttpStatus.CONFLICT, "treatment-plan-item-already-realized");
    }
}
