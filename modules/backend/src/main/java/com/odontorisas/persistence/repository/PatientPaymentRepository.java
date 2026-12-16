package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.PatientPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Acceso a {@link PatientPayment}. Restringido a la organización del contexto automáticamente (RLS + {@code @TenantId}).
 * Solo lectura e inserción: la base rechaza cualquier otra cosa (V36).
 */
public interface PatientPaymentRepository extends JpaRepository<PatientPayment, Long> {

    /** Pagos del paciente, del más reciente al más antiguo. */
    List<PatientPayment> findByPatientIdOrderByPaidOnDescIdDesc(Long patientId);

    Optional<PatientPayment> findByIdAndPatientId(Long id, Long patientId);

    Optional<PatientPayment> findByRequestId(UUID requestId);

    /** Pagos registrados un día en la clínica, en el orden en que entraron. */
    List<PatientPayment> findByPaidOnOrderById(LocalDate paidOn);
}
