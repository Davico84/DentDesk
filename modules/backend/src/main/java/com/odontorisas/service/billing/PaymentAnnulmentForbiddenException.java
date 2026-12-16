package com.odontorisas.service.billing;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Anula quien registró el pago, el mismo día; después, solo un ADMIN (403). */
public class PaymentAnnulmentForbiddenException extends BusinessException {

    public PaymentAnnulmentForbiddenException() {
        super("Solo el administrador puede anular este pago.", HttpStatus.FORBIDDEN, "payment-annulment-forbidden");
    }
}
