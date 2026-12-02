package com.odontorisas.persistence.repository;

import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.persistence.entity.TreatmentPlan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Acceso a {@link TreatmentPlan}. Restringido a la organización del contexto (RLS + {@code @TenantId}). */
public interface TreatmentPlanRepository extends JpaRepository<TreatmentPlan, Long> {

    /** Planes del paciente, del más reciente al más antiguo. */
    List<TreatmentPlan> findByPatientIdOrderByCreatedAtDescIdDesc(Long patientId);

    Optional<TreatmentPlan> findFirstByPatientIdAndStatusIn(Long patientId, Collection<TreatmentPlanStatus> statuses);

    /** {@code SELECT … FOR UPDATE} del plan: toda transición lo toma antes de comprobar el estado (design.md D3). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TreatmentPlan p where p.id = :id and p.patientId = :patientId")
    Optional<TreatmentPlan> findForUpdate(@Param("id") Long id, @Param("patientId") Long patientId);
}
