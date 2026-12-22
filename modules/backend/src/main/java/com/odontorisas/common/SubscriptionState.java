package com.odontorisas.common;

/** Estado de la suscripción de una clínica: siempre calculado por fecha, nunca guardado (add-subscriptions D2). */
public enum SubscriptionState {
    /** En la prueba gratis. */
    TRIAL,
    /** Cubierta por un pago o una cortesía. */
    ACTIVE,
    /** Venció hace 7 días o menos: todo funciona. */
    GRACE,
    /** Pasó la gracia: consulta e imprime, pero no registra. */
    READ_ONLY
}
