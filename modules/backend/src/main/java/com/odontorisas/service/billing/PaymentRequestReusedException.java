package com.odontorisas.service.billing;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** El identificador de solicitud ya registró otro pago, con otros datos (409). */
public class PaymentRequestReusedException extends BusinessException {

    public PaymentRequestReusedException() {
        super("Esa solicitud de pago ya se usó. Revisa si el pago ya figura en la cuenta.", HttpStatus.CONFLICT, "payment-request-reused");
    }
}
