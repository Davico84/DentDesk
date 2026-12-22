package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Plan inexistente (404). */
public class SubscriptionPlanNotFoundException extends BusinessException {

    public SubscriptionPlanNotFoundException() {
        super("El plan no existe.",
            HttpStatus.NOT_FOUND, "subscription-plan-not-found");
    }
}
