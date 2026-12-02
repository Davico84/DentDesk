package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Plan inexistente, de otro paciente o de otra clínica (404): no se distinguen. */
public class TreatmentPlanNotFoundException extends BusinessException {

    public TreatmentPlanNotFoundException() {
        super("El plan de tratamiento no existe.", HttpStatus.NOT_FOUND, "treatment-plan-not-found");
    }
}
