package com.odontorisas.persistence.repository;

import com.odontorisas.persistence.entity.PatientPaymentAnnulment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Acceso a {@link PatientPaymentAnnulment}, con el mismo aislamiento y de solo inserción que los pagos. */
public interface PatientPaymentAnnulmentRepository extends JpaRepository<PatientPaymentAnnulment, Long> {

    boolean existsByPaymentId(Long paymentId);

    List<PatientPaymentAnnulment> findByPaymentIdIn(Collection<Long> paymentIds);

    List<PatientPaymentAnnulment> findByAnnulledOnOrderById(LocalDate annulledOn);
}
