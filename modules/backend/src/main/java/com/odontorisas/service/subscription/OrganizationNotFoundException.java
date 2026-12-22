package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Clínica inexistente (404). */
public class OrganizationNotFoundException extends BusinessException {

    public OrganizationNotFoundException() {
        super("La clínica no existe.",
            HttpStatus.NOT_FOUND, "organization-not-found");
    }
}
