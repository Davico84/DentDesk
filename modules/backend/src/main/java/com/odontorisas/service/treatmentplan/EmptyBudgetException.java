package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Presentar exige al menos un ítem (409). */
public class EmptyBudgetException extends BusinessException {

    public EmptyBudgetException() {
        super("El presupuesto está vacío: agrega al menos un ítem antes de presentarlo.", HttpStatus.CONFLICT, "treatment-plan-empty");
    }
}
