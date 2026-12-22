package com.odontorisas.persistence.entity;

import com.odontorisas.common.PlanModule;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Plan de Dentdesk (add-subscriptions D1). El catálogo cambia por migración; la aplicación solo cambia
 * {@link #listPrice}, y la base no le permite otra cosa.
 */
@Entity
@Table(name = "subscription_plan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionPlan {

    @Id
    @Column(length = 30, updatable = false)
    private String code;

    @Column(nullable = false, length = 60, insertable = false, updatable = false)
    private String name;

    /** Precio mensual en soles; {@code null} = todavía sin precio. */
    @Setter
    @Column(name = "list_price", precision = 10, scale = 2)
    private BigDecimal listPrice;

    /** Si se ofrece: un plan retirado no admite pagos nuevos. */
    @Column(nullable = false, insertable = false, updatable = false)
    private boolean active;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "subscription_plan_module", joinColumns = @JoinColumn(name = "plan_code"))
    @Column(name = "module", nullable = false, length = 40)
    @Enumerated(EnumType.STRING)
    private Set<PlanModule> modules;
}
