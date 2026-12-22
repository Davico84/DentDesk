package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El periodo ya tiene su anulación (409). */
public class SubscriptionPeriodAlreadyAnnulledException extends BusinessException {

    public SubscriptionPeriodAlreadyAnnulledException() {
        super("El periodo ya está anulado.",
            HttpStatus.CONFLICT, "subscription-period-already-annulled");
    }
}
