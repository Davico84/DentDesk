package com.odontorisas.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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

import java.time.Instant;
import java.time.LocalDate;

/**
 * Anulación de un pago como asiento propio (add-patient-billing design.md D4): no modifica el pago. A lo sumo una por
 * pago. De solo inserción, como {@link PatientPayment}.
 */
@Entity
@Immutable
@Table(name = "patient_payment_annulment")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class PatientPaymentAnnulment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private Long paymentId;

    @Column(nullable = false, updatable = false, length = 500)
    private String reason;

    /** Día de la clínica en que se anuló. */
    @Column(name = "annulled_on", nullable = false, updatable = false)
    private LocalDate annulledOn;

    @Column(name = "annulled_at", nullable = false, updatable = false)
    private Instant annulledAt;

    @Column(name = "annulled_by_user_id", nullable = false, updatable = false)
    private Long annulledByUserId;

    @Column(name = "annulled_by_name", nullable = false, updatable = false, length = 120)
    private String annulledByName;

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
