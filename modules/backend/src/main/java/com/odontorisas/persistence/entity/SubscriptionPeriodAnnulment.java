package com.odontorisas.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * Anulación de un periodo como asiento propio (add-subscriptions D4): no modifica el periodo. De solo inserción y sin
 * {@code @TenantId}, como {@link SubscriptionPeriod}.
 */
@Entity
@Immutable
@Table(name = "subscription_period_annulment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class SubscriptionPeriodAnnulment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "period_id", nullable = false, updatable = false)
    private Long periodId;

    @Column(nullable = false, updatable = false, length = 500)
    private String reason;

    @Column(name = "annulled_at", nullable = false, updatable = false)
    private Instant annulledAt;

    @Column(name = "annulled_by_user_id", nullable = false, updatable = false)
    private Long annulledByUserId;
}
