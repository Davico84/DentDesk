package com.odontorisas.persistence.entity;

import com.odontorisas.common.TreatmentLocationKind;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Tratamiento REALIZADO a un paciente (add-treatments design.md D1, D2). De solo inserción: sin setters,
 * {@link Immutable} en Hibernate, sin UPDATE/DELETE para el rol de la aplicación y con trigger en V34. Nombre,
 * código y precio son la copia del tarifario al registrar. Anulado = existe su {@link TreatmentAnnulment}.
 */
@Entity
@Immutable
@Table(name = "treatment")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class Treatment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private Long patientId;

    @Column(name = "procedure_id", nullable = false, updatable = false)
    private Long procedureId;

    @Column(name = "procedure_name", nullable = false, updatable = false, length = 150)
    private String procedureName;

    @Column(name = "procedure_code", updatable = false, length = 30)
    private String procedureCode;

    @Column(nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "performed_on", nullable = false, updatable = false)
    private LocalDate performedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_kind", nullable = false, updatable = false, length = 20)
    private TreatmentLocationKind locationKind;

    /** Números FDI en el orden registrado (el orden de un rango es dato). */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, updatable = false, columnDefinition = "smallint[]")
    private Short[] teeth;

    /** Códigos de una letra de {@code ToothSurface}. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, updatable = false, columnDefinition = "varchar(1)[]")
    private String[] surfaces;

    @Column(updatable = false, length = 1000)
    private String observation;

    @Column(name = "consultation_note_id", updatable = false)
    private Long consultationNoteId;

    /** El ítem del plan que este tratamiento realiza, si lo hay (add-treatment-plans design.md D4). */
    @Column(name = "plan_item_id", updatable = false)
    private Long planItemId;

    @Column(name = "signed_by_user_id", nullable = false, updatable = false)
    private Long signedByUserId;

    @Embedded
    private Signature signature;

    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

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
