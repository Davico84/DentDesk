package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Paciente dado de baja: no se le crea un plan (409, mismo errorType que la nota). */
public class PlanPatientInactiveException extends BusinessException {

    public PlanPatientInactiveException() {
        super("El paciente está dado de baja; primero debe reactivarse.", HttpStatus.CONFLICT, "patient-inactive");
    }
}
