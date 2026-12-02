package com.odontorisas.common;

/**
 * Ciclo del plan de tratamiento (add-treatment-plans design.md D2): {@code BORRADOR → PRESENTADO → ACEPTADO →
 * FINALIZADO}, con salidas {@code ANULADO} (desde borrador o presentado) y {@code ABANDONADO} (solo desde aceptado).
 */
public enum TreatmentPlanStatus {
    BORRADOR,
    PRESENTADO,
    ACEPTADO,
    FINALIZADO,
    ABANDONADO,
    ANULADO;

    /** Vivo: cuenta para "un solo plan vivo por paciente". */
    public boolean live() {
        return this == BORRADOR || this == PRESENTADO || this == ACEPTADO;
    }

    /** Con presupuesto aceptado: sus ítems tienen avance (realizado o pendiente). */
    public boolean accepted() {
        return this == ACEPTADO || this == FINALIZADO || this == ABANDONADO;
    }
}
