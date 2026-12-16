package com.odontorisas.service.billing;

import com.odontorisas.common.IdentityContext;
import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.PaymentMethod;
import com.odontorisas.common.Role;
import com.odontorisas.persistence.entity.PatientPayment;
import com.odontorisas.persistence.entity.PatientPaymentAnnulment;
import com.odontorisas.persistence.entity.User;
import com.odontorisas.persistence.repository.MembershipRepository;
import com.odontorisas.persistence.repository.PatientCharge;
import com.odontorisas.persistence.repository.PatientPaymentAnnulmentRepository;
import com.odontorisas.persistence.repository.PatientPaymentRepository;
import com.odontorisas.persistence.repository.PatientRepository;
import com.odontorisas.persistence.repository.TreatmentRepository;
import com.odontorisas.persistence.repository.UserRepository;
import com.odontorisas.service.billing.ClinicToday.Moment;
import com.odontorisas.service.patient.PatientNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * La cuenta del paciente (add-patient-billing design.md D2–D4): cargos que salen de sus tratamientos, pagos a cuenta y
 * saldo derivado. Es dato administrativo (ADR-0016 D2, ADR-0023): no exige capacidad clínica y no expone nada clínico.
 *
 * <p>Registrar y anular bloquean primero la fila del paciente: los movimientos de una cuenta van en serie, y el saldo
 * que guarda cada pago es exacto. Es el único bloqueo de las dos operaciones.
 */
@Service
@Transactional
public class PatientAccountService {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String REQUEST_UNIQUE = "ux_patient_payment_request";
    private static final int NAME_MAX = 120;

    private final PatientRepository patientRepository;
    private final TreatmentRepository treatmentRepository;
    private final PatientPaymentRepository paymentRepository;
    private final PatientPaymentAnnulmentRepository annulmentRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final ClinicToday clinicToday;

    public PatientAccountService(PatientRepository patientRepository, TreatmentRepository treatmentRepository,
                                 PatientPaymentRepository paymentRepository,
                                 PatientPaymentAnnulmentRepository annulmentRepository,
                                 MembershipRepository membershipRepository, UserRepository userRepository,
                                 ClinicToday clinicToday) {
        this.patientRepository = patientRepository;
        this.treatmentRepository = treatmentRepository;
        this.paymentRepository = paymentRepository;
        this.annulmentRepository = annulmentRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.clinicToday = clinicToday;
    }

    /** {@code requestId} identifica la solicitud: reenviarla no registra otro pago (D3). */
    public record PaymentData(BigDecimal amount, PaymentMethod method, String reference, UUID requestId) {}

    public record PaymentView(Long id, BigDecimal amount, PaymentMethod method, String reference, LocalDate paidOn,
                              Instant registeredAt, String registeredByName, BigDecimal balanceAfter,
                              PaymentAnnulmentView annulment, boolean annullable) {}

    /** Los mismos datos para todos, con o sin capacidad clínica: la lista cerrada de ADR-0023 D1. */
    public record ChargeView(LocalDate performedOn, String procedureName, String procedureCode, BigDecimal price,
                             String dentistName, boolean annulled) {
        static ChargeView from(PatientCharge c) {
            return new ChargeView(c.performedOn(), c.procedureName(), c.procedureCode(), c.price(), c.dentistName(),
                c.annulled());
        }
    }

    /** {@code balance} = cargos − pagos, sin anulados: positivo debe, negativo a favor. */
    public record AccountView(BigDecimal balance, List<ChargeView> charges, List<PaymentView> payments) {}

    /** {@code created} es falso cuando la solicitud ya había registrado el pago que se devuelve. */
    public record RegisteredPayment(PaymentView payment, boolean created) {}

    @Transactional(readOnly = true)
    public AccountView account(Long patientId) {
        patientRepository.findById(patientId).orElseThrow(PatientNotFoundException::new);
        Ledger ledger = ledger(patientId);
        Viewer viewer = viewer();
        return new AccountView(ledger.balance(), ledger.charges().stream().map(ChargeView::from).toList(),
            ledger.payments().stream().map(p -> toView(p, ledger.annulments().get(p.getId()), viewer)).toList());
    }

    /** No mira si el paciente está dado de baja: puede tener deuda y pagarla (spec). */
    public RegisteredPayment register(Long patientId, PaymentData data) {
        patientRepository.lockById(patientId).orElseThrow(PatientNotFoundException::new);
        String reference = data.reference() == null || data.reference().isBlank() ? null : data.reference().strip();

        PatientPayment existing = paymentRepository.findByRequestId(data.requestId()).orElse(null);
        if (existing != null) {
            if (!isSameRequest(existing, patientId, data, reference)) {
                throw new PaymentRequestReusedException();
            }
            PatientPaymentAnnulment annulment = annulmentRepository.findByPaymentIdIn(List.of(existing.getId()))
                .stream().findFirst().orElse(null);
            return new RegisteredPayment(toView(existing, annulment, viewer()), false);
        }

        Moment now = clinicToday.now();
        PatientPayment payment = PatientPayment.builder()
            .patientId(patientId)
            .amount(data.amount())
            .method(data.method())
            .reference(reference)
            .paidOn(now.date())
            .registeredAt(now.instant())
            .registeredByUserId(IdentityContext.get())
            .registeredByName(currentUserName())
            .balanceAfter(ledger(patientId).balance().subtract(data.amount()))
            .requestId(data.requestId())
            .build();
        try {
            payment = paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            // El mismo identificador en dos pacientes a la vez: cada uno bloqueó una fila distinta (D3).
            if (isUniqueViolationOf(e, REQUEST_UNIQUE)) {
                throw new PaymentRequestReusedException();
            }
            throw e;
        }
        return new RegisteredPayment(toView(payment, null, viewer()), true);
    }

    /** Anula quien lo registró, el mismo día de la clínica, o un {@code ADMIN} en cualquier momento (D4). */
    public PaymentView annul(Long patientId, Long paymentId, String reason) {
        patientRepository.lockById(patientId).orElseThrow(PatientNotFoundException::new);
        PatientPayment payment = paymentRepository.findByIdAndPatientId(paymentId, patientId)
            .orElseThrow(PaymentNotFoundException::new);
        Moment now = clinicToday.now();
        Viewer viewer = viewer(now.date());
        if (!viewer.mayAnnul(payment)) {
            throw new PaymentAnnulmentForbiddenException();
        }
        // Con el paciente bloqueado no hay otra anulación en curso; la UNIQUE de V36 queda como red en la base.
        if (annulmentRepository.existsByPaymentId(paymentId)) {
            throw new PaymentAlreadyAnnulledException();
        }
        PatientPaymentAnnulment annulment = annulmentRepository.saveAndFlush(PatientPaymentAnnulment.builder()
            .paymentId(paymentId)
            .reason(reason.strip())
            .annulledOn(now.date())
            .annulledAt(now.instant())
            .annulledByUserId(IdentityContext.get())
            .annulledByName(currentUserName())
            .build());
        return toView(payment, annulment, viewer);
    }

    // ---- apoyo ----

    private record Ledger(List<PatientCharge> charges, List<PatientPayment> payments,
                          Map<Long, PatientPaymentAnnulment> annulments) {

        /** Se deriva siempre de los movimientos: no hay un saldo guardado que pueda contradecirlos. */
        BigDecimal balance() {
            BigDecimal charged = charges.stream().filter(c -> !c.annulled()).map(PatientCharge::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal paid = payments.stream().filter(p -> !annulments.containsKey(p.getId()))
                .map(PatientPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            return charged.subtract(paid);
        }
    }

    private Ledger ledger(Long patientId) {
        List<PatientPayment> payments = paymentRepository.findByPatientIdOrderByPaidOnDescIdDesc(patientId);
        Map<Long, PatientPaymentAnnulment> annulments = annulmentRepository
            .findByPaymentIdIn(payments.stream().map(PatientPayment::getId).toList()).stream()
            .collect(Collectors.toMap(PatientPaymentAnnulment::getPaymentId, Function.identity()));
        return new Ledger(treatmentRepository.findChargesByPatientId(patientId), payments, annulments);
    }

    /** Quién mira: decide qué pagos puede anular, para que el cliente no repita la regla. */
    private record Viewer(Long userId, boolean admin, LocalDate today) {
        boolean mayAnnul(PatientPayment payment) {
            return admin || (payment.getRegisteredByUserId().equals(userId) && payment.getPaidOn().equals(today));
        }
    }

    private Viewer viewer() {
        return viewer(clinicToday.now().date());
    }

    private Viewer viewer(LocalDate today) {
        Long userId = IdentityContext.get();
        boolean admin = membershipRepository.findByUserIdAndOrganizationId(userId, OrganizationContext.get())
            .filter(m -> m.getRole() == Role.ADMIN).isPresent();
        return new Viewer(userId, admin, today);
    }

    private static PaymentView toView(PatientPayment p, PatientPaymentAnnulment annulment, Viewer viewer) {
        return new PaymentView(p.getId(), p.getAmount(), p.getMethod(), p.getReference(), p.getPaidOn(),
            p.getRegisteredAt(), p.getRegisteredByName(), p.getBalanceAfter(), PaymentAnnulmentView.from(annulment),
            annulment == null && viewer.mayAnnul(p));
    }

    private static boolean isSameRequest(PatientPayment existing, Long patientId, PaymentData data, String reference) {
        return existing.getPatientId().equals(patientId)
            && existing.getAmount().compareTo(data.amount()) == 0
            && existing.getMethod() == data.method()
            && Objects.equals(existing.getReference(), reference);
    }

    /** {@code full_name} admite '' en la base y el pago no: sin nombre se usa el correo. */
    private String currentUserName() {
        User user = userRepository.findById(IdentityContext.get()).orElseThrow();
        String name = user.getFullName() == null || user.getFullName().isBlank() ? user.getEmail() : user.getFullName();
        return name.length() <= NAME_MAX ? name : name.substring(0, NAME_MAX);
    }

    private static boolean isUniqueViolationOf(Throwable error, String constraint) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())
                && String.valueOf(sql.getMessage()).contains(constraint)) {
                return true;
            }
        }
        return false;
    }
}
