package com.odontorisas.service.treatmentplan;

import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.persistence.entity.TreatmentPlan;
import com.odontorisas.persistence.repository.TreatmentPlanRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;

/**
 * El plan vivo de un paciente leído en una transacción nueva (add-treatment-plans design.md D1). Lo usa la creación
 * cuando pierde la carrera contra otra: su propia transacción quedó abortada por la violación del índice único y ya
 * no admite consultas, pero el ganador confirmó antes de que el perdedor recibiera el error, así que una transacción
 * nueva lo ve y el {@code 409} puede identificarlo.
 */
@Component
public class LivePlanLookup {

    private final TreatmentPlanRepository planRepository;

    public LivePlanLookup(TreatmentPlanRepository planRepository) {
        this.planRepository = planRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Long livePlanId(Long patientId) {
        return planRepository.findFirstByPatientIdAndStatusIn(patientId,
                EnumSet.of(TreatmentPlanStatus.BORRADOR, TreatmentPlanStatus.PRESENTADO, TreatmentPlanStatus.ACEPTADO))
            .map(TreatmentPlan::getId)
            .orElse(null);
    }
}
