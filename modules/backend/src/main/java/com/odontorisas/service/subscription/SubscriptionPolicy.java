package com.odontorisas.service.subscription;

import com.odontorisas.common.SubscriptionState;

import java.time.LocalDate;

/**
 * Las reglas de fechas de la suscripción, sin base ni reloj (add-subscriptions D2, D3). Todo sale de un solo dato, el
 * <b>último día cubierto</b>: basta porque dentro de la cobertura no puede haber huecos (cada periodo empieza donde
 * termina el anterior y solo se anula el último).
 */
public final class SubscriptionPolicy {

    /** Días con todo habilitado después del último día cubierto. Regla del producto, no configuración. */
    static final int GRACE_DAYS = 7;

    /** Desde cuántos días antes del último día cubierto se avisa al {@code ADMIN}. */
    static final int NOTICE_DAYS = 7;

    private SubscriptionPolicy() {
    }

    /** El mayor entre el fin de la prueba y el último periodo sin anular ({@code null} si no hay ninguno). */
    static LocalDate coveredUntil(LocalDate trialEndsOn, LocalDate lastPeriodDay) {
        return lastPeriodDay != null && lastPeriodDay.isAfter(trialEndsOn) ? lastPeriodDay : trialEndsOn;
    }

    static SubscriptionState stateOn(LocalDate today, LocalDate trialEndsOn, LocalDate coveredUntil) {
        if (!today.isAfter(trialEndsOn)) {
            return SubscriptionState.TRIAL;
        }
        if (!today.isAfter(coveredUntil)) {
            return SubscriptionState.ACTIVE;
        }
        return today.isBefore(readOnlyFrom(coveredUntil)) ? SubscriptionState.GRACE : SubscriptionState.READ_ONLY;
    }

    /** Primer día en solo lectura si no se registra nada más. */
    static LocalDate readOnlyFrom(LocalDate coveredUntil) {
        return coveredUntil.plusDays(GRACE_DAYS + 1L);
    }

    /** Donde empieza un periodo nuevo: a continuación, o hoy si la clínica ya estaba en solo lectura. */
    static LocalDate nextPeriodStart(LocalDate today, LocalDate coveredUntil) {
        return today.isBefore(readOnlyFrom(coveredUntil)) ? coveredUntil.plusDays(1) : today;
    }

    /** Último día de un periodo de meses completos. Un fin de mes que no existe se recorta (31 ene + 1 mes = 27 feb). */
    static LocalDate endOfMonths(LocalDate from, int months) {
        return from.plusMonths(months).minusDays(1);
    }

    static LocalDate endOfDays(LocalDate from, int days) {
        return from.plusDays(days - 1L);
    }

    static boolean expiresSoon(LocalDate today, LocalDate coveredUntil) {
        return !today.isAfter(coveredUntil) && !today.isBefore(coveredUntil.minusDays(NOTICE_DAYS));
    }
}
