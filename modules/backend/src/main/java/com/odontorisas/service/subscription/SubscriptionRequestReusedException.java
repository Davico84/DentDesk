package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El identificador de solicitud ya registró otro periodo, con otros datos o en otra clínica (409). */
public class SubscriptionRequestReusedException extends BusinessException {

    public SubscriptionRequestReusedException() {
        super("Esa solicitud ya se usó con otros datos. Revisa los periodos de la clínica antes de reintentar.",
            HttpStatus.CONFLICT, "subscription-request-reused");
    }
}
