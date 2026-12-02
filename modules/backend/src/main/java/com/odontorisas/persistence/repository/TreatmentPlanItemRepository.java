package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.TreatmentPlanItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Acceso a {@link TreatmentPlanItem}. Restringido a la organización del contexto (RLS + {@code @TenantId}). */
public interface TreatmentPlanItemRepository extends JpaRepository<TreatmentPlanItem, Long> {

    List<TreatmentPlanItem> findByBlockIdInOrderByPositionAscIdAsc(Collection<Long> blockIds);

    long countByBlockId(Long blockId);

    /**
     * {@code SELECT … FOR UPDATE} del ítem: "Realizar" lo toma antes de comprobar que no tenga un tratamiento sin anular,
     * en el mismo orden que el trigger de V35 (ítem → comprobación), así dos registros simultáneos se serializan.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from TreatmentPlanItem i where i.id = :id")
    Optional<TreatmentPlanItem> findForUpdate(@Param("id") Long id);
}
