package com.odontorisas.common;

/**
 * Módulos adicionales que un plan puede habilitar (add-subscriptions D8). Lo clínico básico no está aquí: lo tienen
 * todos los planes. Debe coincidir con el {@code CHECK} de {@code subscription_plan_module} (V37).
 */
public enum PlanModule {
    CLINICAL_IMAGES,
    ELECTRONIC_RECEIPTS
}
