package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Periodo inexistente o de otra clínica (404): no se distinguen. */
public class SubscriptionPeriodNotFoundException extends BusinessException {

    public SubscriptionPeriodNotFoundException() {
        super("El periodo no existe en esa clínica.",
            HttpStatus.NOT_FOUND, "subscription-period-not-found");
    }
}
