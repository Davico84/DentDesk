package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.TreatmentPlanBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Acceso a {@link TreatmentPlanBlock}. Restringido a la organización del contexto (RLS + {@code @TenantId}). */
public interface TreatmentPlanBlockRepository extends JpaRepository<TreatmentPlanBlock, Long> {

    Optional<TreatmentPlanBlock> findByPlanIdAndNumber(Long planId, Short number);

    List<TreatmentPlanBlock> findByPlanIdInOrderByNumberAsc(Collection<Long> planIds);
}
