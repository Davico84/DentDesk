package com.odontorisas.service.billing;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** Pago inexistente, de otro paciente o de otra clínica (404): no se distinguen. */
public class PaymentNotFoundException extends BusinessException {

    public PaymentNotFoundException() {
        super("El pago no existe.", HttpStatus.NOT_FOUND, "payment-not-found");
    }
}
