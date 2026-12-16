package com.odontorisas.service.billing;

import com.odontorisas.persistence.entity.PatientPaymentAnnulment;

import java.time.Instant;

/** Anulación de un pago: motivo, quién y cuándo. */
public record PaymentAnnulmentView(String reason, String annulledByName, Instant annulledAt) {

    static PaymentAnnulmentView from(PatientPaymentAnnulment annulment) {
        return annulment == null ? null
            : new PaymentAnnulmentView(annulment.getReason(), annulment.getAnnulledByName(), annulment.getAnnulledAt());
    }
}
