package com.odontorisas.service.treatment;

import com.odontorisas.common.ClinicalCapacityState;
import com.odontorisas.common.OrganizationContext;
import com.odontorisas.common.PatientStatus;
import com.odontorisas.common.SignerCredential;
import com.odontorisas.common.SignerSnapshot;
import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocation;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.persistence.entity.OrganizationSettings;
import com.odontorisas.persistence.entity.Patient;
import com.odontorisas.persistence.entity.Signature;
import com.odontorisas.persistence.entity.Treatment;
import com.odontorisas.persistence.entity.TreatmentAnnulment;
import com.odontorisas.persistence.entity.TreatmentProcedure;
import com.odontorisas.persistence.repository.ConsultationNoteRepository;
import com.odontorisas.persistence.repository.OrganizationSettingsRepository;
import com.odontorisas.persistence.repository.PatientRepository;
import com.odontorisas.persistence.repository.TreatmentAnnulmentRepository;
import com.odontorisas.persistence.repository.TreatmentProcedureRepository;
import com.odontorisas.persistence.repository.TreatmentRepository;
import com.odontorisas.service.clinicalhistory.ClinicalHistoryService;
import com.odontorisas.service.consultationnote.ClinicalHistoryNotCompletedException;
import com.odontorisas.service.consultationnote.PatientInactiveException;
import com.odontorisas.service.patient.PatientNotFoundException;
import com.odontorisas.service.staff.ClinicalCapacityRequiredException;
import com.odontorisas.service.staff.ClinicalCapacityService;
import com.odontorisas.service.staff.ClinicalCapacityService.CapacityView;
import com.odontorisas.service.treatmentplan.TreatmentPlanService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tratamientos realizados (add-treatments design.md D2–D5). Registrar y anular son firmas: exigen capacidad
 * clínica primero, como la admisión y la nota. Leer es dato clínico (ADR-0016 D2/D3): sin capacidad clínica se
 * deniega, nunca se devuelve una lista vacía o recortada. Nada se modifica ni se borra: anular es insertar un
 * asiento.
 */
@Service
@Transactional
public class TreatmentService {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String ANNULMENT_UNIQUE = "ux_treatment_annulment_treatment";

    private final TreatmentRepository treatmentRepository;
    private final TreatmentAnnulmentRepository annulmentRepository;
    private final TreatmentProcedureRepository procedureRepository;
    private final PatientRepository patientRepository;
    private final ConsultationNoteRepository noteRepository;
    private final OrganizationSettingsRepository settingsRepository;
    private final ClinicalHistoryService clinicalHistoryService;
    private final ClinicalCapacityService capacityService;
    private final TreatmentPlanService treatmentPlanService;
    private final Clock clock;

    public TreatmentService(TreatmentRepository treatmentRepository, TreatmentAnnulmentRepository annulmentRepository,
                            TreatmentProcedureRepository procedureRepository, PatientRepository patientRepository,
                            ConsultationNoteRepository noteRepository, OrganizationSettingsRepository settingsRepository,
                            ClinicalHistoryService clinicalHistoryService, ClinicalCapacityService capacityService,
                            TreatmentPlanService treatmentPlanService, Clock clock) {
        this.treatmentRepository = treatmentRepository;
        this.annulmentRepository = annulmentRepository;
        this.procedureRepository = procedureRepository;
        this.patientRepository = patientRepository;
        this.noteRepository = noteRepository;
        this.settingsRepository = settingsRepository;
        this.clinicalHistoryService = clinicalHistoryService;
        this.capacityService = capacityService;
        this.treatmentPlanService = treatmentPlanService;
        this.clock = clock;
    }

    /** Datos del registro, ya validados en el DTO salvo lo que solo sabe el servicio (D3). */
    public record RegisterData(Long procedureId, LocalDate performedOn, TreatmentLocation location, BigDecimal price,
                               String observation, Long consultationNoteId, Long planItemId) {}

    public record AnnulmentView(String reason, SignerCredential signer, Long signedByUserId, Instant annulledAt) {}

    public record TreatmentView(Long id, Long patientId, Long procedureId, String procedureName, String procedureCode,
                                BigDecimal price, LocalDate performedOn, TreatmentLocationKind locationKind,
                                List<Integer> teeth, List<ToothSurface> surfaces, String observation,
                                Long consultationNoteId, Long planItemId, Long signedByUserId, SignerCredential signer,
                                Instant registeredAt, AnnulmentView annulment) {
        public boolean annulled() {
            return annulment != null;
        }
    }

    public record PatientTreatments(List<TreatmentView> items, BigDecimal totalRegistered, boolean enabledForTreatment) {}

    // ---- lectura: dato clínico (D4) ----

    @Transactional(readOnly = true)
    public PatientTreatments list(Long patientId, Long consultationNoteId) {
        requireClinicalReader();
        requirePatient(patientId);
        List<Treatment> treatments = consultationNoteId == null
            ? treatmentRepository.findByPatientIdOrderByPerformedOnDescIdDesc(patientId)
            : treatmentRepository.findByPatientIdAndConsultationNoteIdOrderByPerformedOnDescIdDesc(patientId,
                consultationNoteId);
        Map<Long, TreatmentAnnulment> annulments = annulmentRepository
            .findByTreatmentIdIn(treatments.stream().map(Treatment::getId).toList()).stream()
            .collect(Collectors.toMap(TreatmentAnnulment::getTreatmentId, Function.identity()));
        List<TreatmentView> items = treatments.stream().map(t -> toView(t, annulments.get(t.getId()))).toList();
        BigDecimal total = items.stream().filter(v -> !v.annulled()).map(TreatmentView::price)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PatientTreatments(items, total,
            clinicalHistoryService.getEnablementStatus(patientId).enabledForTreatment());
    }

    @Transactional(readOnly = true)
    public TreatmentView get(Long patientId, Long treatmentId) {
        requireClinicalReader();
        Treatment treatment = treatmentRepository.findByIdAndPatientId(treatmentId, patientId)
            .orElseThrow(TreatmentNotFoundException::new);
        return toView(treatment, annulmentRepository.findByTreatmentId(treatmentId).orElse(null));
    }

    private void requireClinicalReader() {
        CapacityView capacity = capacityService.current()
            .orElseThrow(() -> ClinicalCapacityRequiredException.toRead(ClinicalCapacityState.INACTIVE_MEMBERSHIP, null));
        if (!capacity.enabled()) {
            throw ClinicalCapacityRequiredException.toRead(capacity.state(), capacity.licensedUntil());
        }
    }

    // ---- registrar (D3) ----

    public TreatmentView register(Long patientId, RegisterData data) {
        SignerSnapshot signer = capacityService.require();
        Patient patient = requirePatient(patientId);
        if (patient.getStatus() != PatientStatus.ACTIVE) {
            throw new PatientInactiveException();
        }
        if (!clinicalHistoryService.getEnablementStatus(patientId).enabledForTreatment()) {
            throw new ClinicalHistoryNotCompletedException();
        }
        TreatmentProcedure procedure = procedureRepository.findById(data.procedureId())
            .orElseThrow(() -> new InvalidTreatmentException("procedureId", "El procedimiento no existe."));
        if (!procedure.isActive()) {
            throw new ProcedureInactiveException();
        }
        if (data.performedOn().isAfter(LocalDate.now(clock.withZone(clinicZone())))) {
            throw new InvalidTreatmentException("performedOn",
                "La fecha de realización no puede ser posterior a hoy.");
        }
        TreatmentLocation location = data.location().validated();
        if (data.consultationNoteId() != null) {
            noteRepository.findById(data.consultationNoteId())
                .filter(note -> note.getPatientId().equals(patientId))
                .orElseThrow(() -> new InvalidTreatmentException("consultationNoteId",
                    "La nota de consulta no existe o no es de este paciente."));
        }
        if (data.planItemId() != null) {
            // Ítem → comprobación, el mismo orden que el trigger de V35 (add-treatment-plans design.md D4).
            treatmentPlanService.lockRealizableItem(patientId, data.planItemId(), procedure.getId());
        }

        Treatment treatment = Treatment.builder()
            .patientId(patientId)
            .procedureId(procedure.getId())
            .procedureName(procedure.getName())
            .procedureCode(procedure.getCode())
            .price(data.price() != null ? data.price() : procedure.getPrice())
            .performedOn(data.performedOn())
            .locationKind(location.kind())
            .teeth(location.teeth().stream().map(Integer::shortValue).toArray(Short[]::new))
            .surfaces(location.surfaces().stream().map(ToothSurface::code).toArray(String[]::new))
            .observation(blankToNull(data.observation()))
            .consultationNoteId(data.consultationNoteId())
            .planItemId(data.planItemId())
            .signedByUserId(signer.userId())
            .signature(Signature.of(signer))
            .registeredAt(clock.instant())
            .build();
        return toView(treatmentRepository.saveAndFlush(treatment), null);
    }

    // ---- anular (D3) ----

    public TreatmentView annul(Long patientId, Long treatmentId, String reason) {
        SignerSnapshot signer = capacityService.require();
        Treatment treatment = treatmentRepository.findByIdAndPatientId(treatmentId, patientId)
            .orElseThrow(TreatmentNotFoundException::new);
        if (!treatment.getSignedByUserId().equals(signer.userId())) {
            throw new NotTreatmentAuthorException();
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidTreatmentException("reason", "El motivo de la anulación es obligatorio.");
        }
        if (annulmentRepository.findByTreatmentId(treatmentId).isPresent()) {
            throw new TreatmentAlreadyAnnulledException();
        }
        TreatmentAnnulment annulment = TreatmentAnnulment.builder()
            .treatmentId(treatmentId)
            .reason(reason.strip())
            .signedByUserId(signer.userId())
            .signature(Signature.of(signer))
            .annulledAt(clock.instant())
            .build();
        try {
            annulment = annulmentRepository.saveAndFlush(annulment);
        } catch (DataIntegrityViolationException e) {
            // Dos anulaciones simultáneas: la UNIQUE (treatment_id) deja pasar una (D3).
            if (isUniqueViolationOf(e, ANNULMENT_UNIQUE)) {
                throw new TreatmentAlreadyAnnulledException();
            }
            throw e;
        }
        return toView(treatment, annulment);
    }

    // ---- apoyo ----

    private Patient requirePatient(Long patientId) {
        return patientRepository.findById(patientId).orElseThrow(PatientNotFoundException::new);
    }

    private ZoneId clinicZone() {
        String timezone = settingsRepository.findById(OrganizationContext.get())
            .map(OrganizationSettings::getTimezone)
            .orElse(OrganizationSettings.DEFAULT_TIMEZONE);
        return ZoneId.of(timezone);
    }

    private static TreatmentView toView(Treatment t, TreatmentAnnulment a) {
        AnnulmentView annulment = a == null ? null
            : new AnnulmentView(a.getReason(), Signature.read(a.getSignature()), a.getSignedByUserId(), a.getAnnulledAt());
        return new TreatmentView(t.getId(), t.getPatientId(), t.getProcedureId(), t.getProcedureName(),
            t.getProcedureCode(), t.getPrice(), t.getPerformedOn(), t.getLocationKind(),
            Arrays.stream(t.getTeeth()).map(Short::intValue).toList(),
            Arrays.stream(t.getSurfaces()).map(TreatmentService::surface).toList(),
            t.getObservation(), t.getConsultationNoteId(), t.getPlanItemId(), t.getSignedByUserId(),
            Signature.read(t.getSignature()),
            t.getRegisteredAt(), annulment);
    }

    private static ToothSurface surface(String code) {
        return Arrays.stream(ToothSurface.values()).filter(s -> s.code().equals(code)).findFirst()
            .orElseThrow(() -> new IllegalStateException("Superficie desconocida en la base: " + code));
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

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
