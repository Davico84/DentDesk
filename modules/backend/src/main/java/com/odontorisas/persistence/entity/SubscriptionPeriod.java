package com.odontorisas.persistence.entity;

import com.odontorisas.common.SubscriptionPeriodKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Periodo cubierto por un pago de la clínica o por una cortesía (add-subscriptions D1). De solo inserción: sin setters,
 * {@link Immutable}, sin UPDATE/DELETE para el rol de la aplicación y con trigger en V37.
 *
 * <p><b>Sin {@code @TenantId}, a propósito</b> (D6, ADR-0024): lo registra la plataforma, que no tiene organización en
 * el contexto, y el filtro de Hibernate no le mostraría nada. Aísla la RLS; además, los repositorios reciben siempre el
 * {@code organizationId}.
 */
@Entity
@Immutable
@Table(name = "subscription_period")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class SubscriptionPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private SubscriptionPeriodKind kind;

    /** {@code null} en una cortesía que prolonga la prueba. */
    @Column(name = "plan_code", updatable = false, length = 30)
    private String planCode;

    @Column(name = "covers_from", nullable = false, updatable = false)
    private LocalDate coversFrom;

    /** Último día cubierto, inclusive. */
    @Column(name = "covers_until", nullable = false, updatable = false)
    private LocalDate coversUntil;

    @Column(updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(updatable = false)
    private Integer months;

    /** Solo constancia: la cobertura depende del día del registro. */
    @Column(name = "transferred_on", updatable = false)
    private LocalDate transferredOn;

    @Column(name = "operation_number", updatable = false, length = 60)
    private String operationNumber;

    @Column(updatable = false, length = 500)
    private String reason;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

    @Column(name = "registered_by_user_id", nullable = false, updatable = false)
    private Long registeredByUserId;
}
