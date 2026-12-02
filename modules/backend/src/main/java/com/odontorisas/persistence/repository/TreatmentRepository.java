package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.Treatment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Acceso a {@link Treatment}. Restringido a la organización del contexto automáticamente (RLS + {@code @TenantId}).
 * Solo lectura e inserción: la base rechaza cualquier otra cosa (V34).
 */
public interface TreatmentRepository extends JpaRepository<Treatment, Long> {

    /** Tratamientos del paciente, del más reciente al más antiguo por fecha de realización. */
    List<Treatment> findByPatientIdOrderByPerformedOnDescIdDesc(Long patientId);

    List<Treatment> findByPatientIdAndConsultationNoteIdOrderByPerformedOnDescIdDesc(Long patientId, Long noteId);

    Optional<Treatment> findByIdAndPatientId(Long id, Long patientId);

    /** Tratamientos que realizan alguno de estos ítems de plan (el avance del plan los cruza con las anulaciones). */
    List<Treatment> findByPlanItemIdIn(Collection<Long> planItemIds);

    /** Una nota con tratamientos enlazados no está vacía: no se descarta (la FK de V34 tampoco lo permitiría). */
    long countByConsultationNoteId(Long noteId);
}
