package com.odontorisas.persistence.entity;

import com.odontorisas.common.PaymentMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.TenantId;
import org.hibernate.annotations.UpdateTimestamp;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Pago a cuenta de un paciente (add-patient-billing design.md D1, D3). De solo inserción, como {@link Treatment}: sin
 * setters, {@link Immutable}, sin UPDATE/DELETE para el rol de la aplicación y con trigger en V36. Anulado = existe su
 * {@link PatientPaymentAnnulment}.
 */
@Entity
@Immutable
@Table(name = "patient_payment")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class PatientPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private Long patientId;

    @Column(nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private PaymentMethod method;

    @Column(updatable = false, length = 60)
    private String reference;

    /** Día de la clínica en que se registró. */
    @Column(name = "paid_on", nullable = false, updatable = false)
    private LocalDate paidOn;

    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

    @Column(name = "registered_by_user_id", nullable = false, updatable = false)
    private Long registeredByUserId;

    /** Copia del nombre al registrar, como la firma de un tratamiento. */
    @Column(name = "registered_by_name", nullable = false, updatable = false, length = 120)
    private String registeredByName;

    /** Saldo que quedó tras este pago; negativo = a favor del paciente. No se recalcula nunca. */
    @Column(name = "balance_after", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal balanceAfter;

    /** Identificador de la solicitud que lo creó: un reintento devuelve este mismo pago. */
    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Siempre igual a {@link #createdAt}: la fila no se actualiza nunca (autoría completa, §8.6). */
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, updatable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, updatable = false)
    private Long updatedBy;
}
