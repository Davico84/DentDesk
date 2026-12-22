package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, String> {

    List<SubscriptionPlan> findAllByOrderByCode();
}
