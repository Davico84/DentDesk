package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El tratamiento ya tiene su anulación: se anula a lo sumo una vez (409). */
public class TreatmentAlreadyAnnulledException extends BusinessException {

    public TreatmentAlreadyAnnulledException() {
        super("El tratamiento ya está anulado.", HttpStatus.CONFLICT, "treatment-already-annulled");
    }
}
