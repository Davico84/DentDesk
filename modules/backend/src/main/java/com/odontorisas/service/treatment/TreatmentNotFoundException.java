package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Tratamiento inexistente, de otro paciente o de otra clínica (404): no se distinguen. */
public class TreatmentNotFoundException extends BusinessException {

    public TreatmentNotFoundException() {
        super("El tratamiento no existe.", HttpStatus.NOT_FOUND, "treatment-not-found");
    }
}
