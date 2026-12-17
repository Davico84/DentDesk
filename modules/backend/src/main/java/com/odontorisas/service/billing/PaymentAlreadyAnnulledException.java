package com.odontorisas.service.billing;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El pago ya tiene su anulación: se anula a lo sumo una vez (409). */
public class PaymentAlreadyAnnulledException extends BusinessException {

    public PaymentAlreadyAnnulledException() {
        super("El pago ya está anulado.", HttpStatus.CONFLICT, "payment-already-annulled");
    }
}
