package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** El paciente ya tiene un plan vivo (409): lleva su id para que el cliente lo abra (design.md D1). */
public class PlanAlreadyLiveException extends BusinessException {

    private final Long currentPlanId;

    public PlanAlreadyLiveException(Long currentPlanId) {
        super("El paciente ya tiene un plan de tratamiento en curso.", HttpStatus.CONFLICT, "treatment-plan-already-live");
        this.currentPlanId = currentPlanId;
    }

    @Override
    public Map<String, Object> getProperties() {
        return currentPlanId == null ? Map.of() : Map.of("currentPlanId", currentPlanId);
    }
}
