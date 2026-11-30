package com.odontorisas.service.treatment;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Solo quien registró un tratamiento puede anularlo, aunque otro sea ADMIN (403). */
public class NotTreatmentAuthorException extends BusinessException {

    public NotTreatmentAuthorException() {
        super("Solo quien registró el tratamiento puede anularlo.", HttpStatus.FORBIDDEN, "treatment-not-author");
    }
}
