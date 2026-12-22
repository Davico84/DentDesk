package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.SubscriptionPeriodAnnulment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionPeriodAnnulmentRepository extends JpaRepository<SubscriptionPeriodAnnulment, Long> {

    List<SubscriptionPeriodAnnulment> findByOrganizationId(Long organizationId);
}
