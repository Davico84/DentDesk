package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatmentplan.TreatmentPlanService.PatientPlans;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** El plan vivo del paciente (si lo hay) y su historial, del más reciente al más antiguo. */
public record PatientTreatmentPlansResponse(
    TreatmentPlanResponse current,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TreatmentPlanResponse> history,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Si se puede crear un plan (Historia sellada).")
    boolean enabledForTreatment) {

    public static PatientTreatmentPlansResponse from(PatientPlans p) {
        return new PatientTreatmentPlansResponse(TreatmentPlanResponse.from(p.current()),
            p.history().stream().map(TreatmentPlanResponse::from).toList(), p.enabledForTreatment());
    }
}
