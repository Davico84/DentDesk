package com.odontorisas.service.subscription;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

/** La clínica está en solo lectura por su suscripción: no puede registrar (403, add-subscriptions D5). */
public class SubscriptionReadOnlyException extends BusinessException {

    public SubscriptionReadOnlyException() {
        super("La clínica está en solo lectura porque venció su suscripción con Dentdesk. Puedes consultar e imprimir, pero no registrar cambios.",
            HttpStatus.FORBIDDEN, "subscription-read-only");
    }
}
