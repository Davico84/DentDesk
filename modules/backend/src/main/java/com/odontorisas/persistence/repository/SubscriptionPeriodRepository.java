package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.SubscriptionPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** La entidad no lleva {@code @TenantId}: toda consulta de una clínica recibe su {@code organizationId}. */
public interface SubscriptionPeriodRepository extends JpaRepository<SubscriptionPeriod, Long> {

    List<SubscriptionPeriod> findByOrganizationIdOrderByIdDesc(Long organizationId);

    Optional<SubscriptionPeriod> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Sin clínica, a propósito: el identificador de solicitud es único entre todas. */
    Optional<SubscriptionPeriod> findByRequestId(UUID requestId);

    /** Último día cubierto por un periodo sin anular; vacío si no hay ninguno. */
    @Query("select max(p.coversUntil) from SubscriptionPeriod p where p.organizationId = :organizationId "
        + "and not exists (select 1 from SubscriptionPeriodAnnulment a where a.periodId = p.id)")
    Optional<LocalDate> findLastCoveredDay(@Param("organizationId") Long organizationId);
}
