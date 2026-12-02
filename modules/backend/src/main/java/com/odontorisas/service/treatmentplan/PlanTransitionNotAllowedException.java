package com.odontorisas.service.treatmentplan;

import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** Transición que el estado actual del plan no admite (409), con ese estado (design.md D2/D3). */
public class PlanTransitionNotAllowedException extends BusinessException {

    private final TreatmentPlanStatus currentStatus;

    public PlanTransitionNotAllowedException(TreatmentPlanStatus currentStatus, String message) {
        super(message, HttpStatus.CONFLICT, "treatment-plan-transition-not-allowed");
        this.currentStatus = currentStatus;
    }

    @Override
    public Map<String, Object> getProperties() {
        return Map.of("currentStatus", currentStatus.name());
    }
}
