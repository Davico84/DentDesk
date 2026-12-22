package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Hay un periodo posterior sin anular (409). */
public class SubscriptionPeriodNotLastException extends BusinessException {

    public SubscriptionPeriodNotLastException() {
        super("Solo se anula el último periodo vigente. Anula primero el más reciente.",
            HttpStatus.CONFLICT, "subscription-period-not-last");
    }
}
