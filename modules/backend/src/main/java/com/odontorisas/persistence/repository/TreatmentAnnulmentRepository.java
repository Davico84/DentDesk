package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.TreatmentAnnulment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Acceso a {@link TreatmentAnnulment}. Restringido a la organización del contexto (RLS + {@code @TenantId}). */
public interface TreatmentAnnulmentRepository extends JpaRepository<TreatmentAnnulment, Long> {

    Optional<TreatmentAnnulment> findByTreatmentId(Long treatmentId);

    List<TreatmentAnnulment> findByTreatmentIdIn(Collection<Long> treatmentIds);
}
