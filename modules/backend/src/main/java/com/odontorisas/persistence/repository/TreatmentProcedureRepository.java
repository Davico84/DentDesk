package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.TreatmentProcedure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Acceso a {@link TreatmentProcedure}. Restringido a la organización del contexto automáticamente (RLS +
 * {@code @TenantId}).
 */
public interface TreatmentProcedureRepository extends JpaRepository<TreatmentProcedure, Long> {

    /**
     * Tarifario ordenado por nombre. {@code q} llega en minúsculas y con los comodines de {@code LIKE} escapados
     * con {@code !}; busca en nombre o código (vacío = todo). {@code activeOnly} deja fuera los desactivados
     * (add-treatments, "Consulta del tarifario para el personal").
     */
    @Query("select p from TreatmentProcedure p where (:activeOnly = false or p.active = true) "
        + "and (:q = '' or lower(p.name) like concat('%', :q, '%') escape '!' "
        + "or lower(coalesce(p.code, '')) like concat('%', :q, '%') escape '!') "
        + "order by lower(p.name), p.id")
    List<TreatmentProcedure> search(@Param("q") String q, @Param("activeOnly") boolean activeOnly);

    boolean existsByActiveTrue();
}
