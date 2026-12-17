package com.odontorisas.service.billing;

import com.odontorisas.common.FieldValidationException;
import com.odontorisas.common.PaymentMethod;
import com.odontorisas.persistence.entity.Patient;
import com.odontorisas.persistence.entity.PatientPayment;
import com.odontorisas.persistence.entity.PatientPaymentAnnulment;
import com.odontorisas.persistence.repository.PatientPaymentAnnulmentRepository;
import com.odontorisas.persistence.repository.PatientPaymentRepository;
import com.odontorisas.persistence.repository.PatientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * La caja del día (add-patient-billing design.md D5): los pagos registrados en una fecha y sus totales. Un pago anulado
 * nunca suma, cuando sea que se haya anulado; las anulaciones de ese día sobre pagos anteriores van aparte, sin
 * restarse. Solo para {@code ADMIN} ({@code @PreAuthorize} en el controller).
 */
@Service
@Transactional(readOnly = true)
public class CashRegisterService {

    private final PatientPaymentRepository paymentRepository;
    private final PatientPaymentAnnulmentRepository annulmentRepository;
    private final PatientRepository patientRepository;
    private final ClinicToday clinicToday;

    public CashRegisterService(PatientPaymentRepository paymentRepository,
                               PatientPaymentAnnulmentRepository annulmentRepository,
                               PatientRepository patientRepository, ClinicToday clinicToday) {
        this.paymentRepository = paymentRepository;
        this.annulmentRepository = annulmentRepository;
        this.patientRepository = patientRepository;
        this.clinicToday = clinicToday;
    }

    public record CashPaymentView(Long id, Long patientId, String patientName, BigDecimal amount, PaymentMethod method,
                                  String reference, LocalDate paidOn, Instant registeredAt, String registeredByName,
                                  PaymentAnnulmentView annulment) {}

    /** {@code totalsByMethod} trae solo los medios con algún pago sin anular ese día. */
    public record CashRegisterView(LocalDate date, BigDecimal total, Map<PaymentMethod, BigDecimal> totalsByMethod,
                                   List<CashPaymentView> payments, List<CashPaymentView> previousDayAnnulments) {}

    /** @param requested día a consultar, o {@code null} para hoy en la zona de la clínica */
    public CashRegisterView forDate(LocalDate requested) {
        LocalDate today = clinicToday.now().date();
        LocalDate date = requested == null ? today : requested;
        if (date.isAfter(today)) {
            throw new FieldValidationException("date", "La fecha no puede ser posterior a hoy.");
        }

        List<PatientPayment> payments = paymentRepository.findByPaidOnOrderById(date);
        Map<Long, PatientPaymentAnnulment> annulments = byPayment(
            annulmentRepository.findByPaymentIdIn(payments.stream().map(PatientPayment::getId).toList()));
        Map<Long, PatientPaymentAnnulment> annulledThatDay = byPayment(
            annulmentRepository.findByAnnulledOnOrderById(date));
        List<PatientPayment> previous = paymentRepository.findAllById(annulledThatDay.keySet()).stream()
            .filter(p -> p.getPaidOn().isBefore(date))
            .sorted(Comparator.comparing((PatientPayment p) -> annulledThatDay.get(p.getId()).getId()))
            .toList();
        Map<Long, String> names = patientNames(Stream.concat(payments.stream(), previous.stream())
            .map(PatientPayment::getPatientId).collect(Collectors.toSet()));

        Map<PaymentMethod, BigDecimal> totals = new EnumMap<>(PaymentMethod.class);
        payments.stream().filter(p -> !annulments.containsKey(p.getId()))
            .forEach(p -> totals.merge(p.getMethod(), p.getAmount(), BigDecimal::add));
        BigDecimal total = totals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CashRegisterView(date, total, totals,
            payments.stream().map(p -> toView(p, annulments.get(p.getId()), names)).toList(),
            previous.stream().map(p -> toView(p, annulledThatDay.get(p.getId()), names)).toList());
    }

    private static Map<Long, PatientPaymentAnnulment> byPayment(List<PatientPaymentAnnulment> annulments) {
        return annulments.stream()
            .collect(Collectors.toMap(PatientPaymentAnnulment::getPaymentId, Function.identity()));
    }

    private Map<Long, String> patientNames(Collection<Long> patientIds) {
        return patientRepository.findAllById(patientIds).stream()
            .collect(Collectors.toMap(Patient::getId, Patient::getFullName));
    }

    private static CashPaymentView toView(PatientPayment p, PatientPaymentAnnulment annulment, Map<Long, String> names) {
        return new CashPaymentView(p.getId(), p.getPatientId(), names.get(p.getPatientId()), p.getAmount(),
            p.getMethod(), p.getReference(), p.getPaidOn(), p.getRegisteredAt(), p.getRegisteredByName(),
            PaymentAnnulmentView.from(annulment));
    }
}
