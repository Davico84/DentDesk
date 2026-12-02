package com.odontorisas.service.treatmentplan;

import com.odontorisas.common.ClinicalCapacityState;
import com.odontorisas.common.FieldValidationException;
import com.odontorisas.common.IdentityContext;
import com.odontorisas.common.PatientStatus;
import com.odontorisas.common.SignerCredential;
import com.odontorisas.common.SignerSnapshot;
import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocation;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.common.TreatmentPlanStatus;
import com.odontorisas.persistence.entity.Patient;
import com.odontorisas.persistence.entity.Signature;
import com.odontorisas.persistence.entity.Treatment;
import com.odontorisas.persistence.entity.TreatmentAnnulment;
import com.odontorisas.persistence.entity.TreatmentPlan;
import com.odontorisas.persistence.entity.TreatmentPlanBlock;
import com.odontorisas.persistence.entity.TreatmentPlanItem;
import com.odontorisas.persistence.entity.TreatmentProcedure;
import com.odontorisas.persistence.repository.PatientRepository;
import com.odontorisas.persistence.repository.TreatmentAnnulmentRepository;
import com.odontorisas.persistence.repository.TreatmentPlanBlockRepository;
import com.odontorisas.persistence.repository.TreatmentPlanItemRepository;
import com.odontorisas.persistence.repository.TreatmentPlanRepository;
import com.odontorisas.persistence.repository.TreatmentProcedureRepository;
import com.odontorisas.persistence.repository.TreatmentRepository;
import com.odontorisas.service.clinicalhistory.ClinicalHistoryService;
import com.odontorisas.service.patient.PatientNotFoundException;
import com.odontorisas.service.staff.ClinicalCapacityRequiredException;
import com.odontorisas.service.staff.ClinicalCapacityService;
import com.odontorisas.service.staff.ClinicalCapacityService.CapacityView;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Plan de tratamiento del paciente y su presupuesto (add-treatment-plans design.md D1–D6). Todo es dato clínico: leer
 * y escribir exigen capacidad clínica (ADR-0016). Toda transición toma el plan con {@code FOR UPDATE} y mueve el
 * presupuesto original según la matriz de D2, que la base también garantiza (V35). El avance de cada ítem no se
 * guarda: se deriva de los tratamientos que lo apuntan, leídos desde la persistencia para no depender del dominio de
 * tratamientos (D5).
 */
@Service
@Transactional
public class TreatmentPlanService {

    private static final Set<TreatmentPlanStatus> LIVE =
        EnumSet.of(TreatmentPlanStatus.BORRADOR, TreatmentPlanStatus.PRESENTADO, TreatmentPlanStatus.ACEPTADO);
    private static final Short ORIGINAL = 1;
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String LIVE_INDEX = "ux_treatment_plan_live";

    private final TreatmentPlanRepository planRepository;
    private final TreatmentPlanBlockRepository blockRepository;
    private final TreatmentPlanItemRepository itemRepository;
    private final TreatmentProcedureRepository procedureRepository;
    private final TreatmentRepository treatmentRepository;
    private final TreatmentAnnulmentRepository annulmentRepository;
    private final PatientRepository patientRepository;
    private final ClinicalHistoryService clinicalHistoryService;
    private final ClinicalCapacityService capacityService;
    private final LivePlanLookup livePlanLookup;
    private final Clock clock;

    public TreatmentPlanService(TreatmentPlanRepository planRepository, TreatmentPlanBlockRepository blockRepository,
                                TreatmentPlanItemRepository itemRepository,
                                TreatmentProcedureRepository procedureRepository,
                                TreatmentRepository treatmentRepository, TreatmentAnnulmentRepository annulmentRepository,
                                PatientRepository patientRepository, ClinicalHistoryService clinicalHistoryService,
                                ClinicalCapacityService capacityService, LivePlanLookup livePlanLookup, Clock clock) {
        this.planRepository = planRepository;
        this.blockRepository = blockRepository;
        this.itemRepository = itemRepository;
        this.procedureRepository = procedureRepository;
        this.treatmentRepository = treatmentRepository;
        this.annulmentRepository = annulmentRepository;
        this.patientRepository = patientRepository;
        this.clinicalHistoryService = clinicalHistoryService;
        this.capacityService = capacityService;
        this.livePlanLookup = livePlanLookup;
        this.clock = clock;
    }

    /** Un ítem del presupuesto, ya validado en el DTO salvo la ubicación y el procedimiento (los valida el servicio). */
    public record ItemData(Long procedureId, TreatmentLocation location, BigDecimal price) {}

    public enum ItemProgress { REALIZADO, PENDIENTE }

    public record ItemView(Long id, Long procedureId, String procedureName, String procedureCode, BigDecimal price,
                           TreatmentLocationKind locationKind, List<Integer> teeth, List<ToothSurface> surfaces,
                           int position, ItemProgress progress, Long treatmentId) {}

    public record BlockView(Long id, int number, String status, Instant presentedAt, Long presentedBy,
                            Instant acceptedAt, Long acceptedBy, SignerCredential signer, BigDecimal approvedAmount,
                            BigDecimal total, List<ItemView> items) {}

    public record PlanView(Long id, Long patientId, TreatmentPlanStatus status, Long copiedFromPlanId, Instant createdAt,
                           Instant closedAt, Long closedBy, String closeReason, List<BlockView> blocks,
                           BigDecimal approvedAmount, BigDecimal realizedAmount, BigDecimal pendingAmount) {}

    public record PatientPlans(PlanView current, List<PlanView> history, boolean enabledForTreatment) {}

    // ---- lectura: dato clínico ----

    @Transactional(readOnly = true)
    public PatientPlans plansOf(Long patientId) {
        requireClinicalReader();
        requirePatient(patientId);
        List<TreatmentPlan> plans = planRepository.findByPatientIdOrderByCreatedAtDescIdDesc(patientId);
        List<PlanView> views = toViews(plans);
        PlanView current = views.stream().filter(v -> v.status().live()).findFirst().orElse(null);
        List<PlanView> history = views.stream().filter(v -> !v.status().live()).toList();
        return new PatientPlans(current, history,
            clinicalHistoryService.getEnablementStatus(patientId).enabledForTreatment());
    }

    private void requireClinicalReader() {
        CapacityView capacity = capacityService.current()
            .orElseThrow(() -> ClinicalCapacityRequiredException.toRead(ClinicalCapacityState.INACTIVE_MEMBERSHIP, null));
        if (!capacity.enabled()) {
            throw ClinicalCapacityRequiredException.toRead(capacity.state(), capacity.licensedUntil());
        }
    }

    // ---- crear (D1, D6) ----

    public PlanView create(Long patientId, Long copyFromPlanId) {
        capacityService.require();
        Patient patient = requirePatient(patientId);
        if (patient.getStatus() != PatientStatus.ACTIVE) {
            throw new PlanPatientInactiveException();
        }
        if (!clinicalHistoryService.getEnablementStatus(patientId).enabledForTreatment()) {
            throw new PlanRequiresSealedHistoryException();
        }
        planRepository.findFirstByPatientIdAndStatusIn(patientId, LIVE)
            .ifPresent(live -> {
                throw new PlanAlreadyLiveException(live.getId());
            });
        List<TreatmentPlanItem> toCopy = copyFromPlanId == null ? List.of() : itemsToCopy(patientId, copyFromPlanId);

        TreatmentPlan plan;
        TreatmentPlanBlock block;
        try {
            plan = planRepository.saveAndFlush(TreatmentPlan.builder()
                .patientId(patientId)
                .copiedFromPlanId(copyFromPlanId)
                .build());
            block = blockRepository.saveAndFlush(TreatmentPlanBlock.builder().planId(plan.getId()).number(ORIGINAL).build());
        } catch (DataIntegrityViolationException e) {
            // Dos creaciones simultáneas: el índice único parcial deja pasar una (D1).
            if (isUniqueViolationOf(e, LIVE_INDEX)) {
                throw new PlanAlreadyLiveException(livePlanLookup.livePlanId(patientId));
            }
            throw e;
        }
        int position = 0;
        for (TreatmentPlanItem source : toCopy) {
            itemRepository.save(TreatmentPlanItem.builder()
                .blockId(block.getId())
                .procedureId(source.getProcedureId())
                .procedureName(source.getProcedureName())
                .procedureCode(source.getProcedureCode())
                .price(source.getPrice())
                .locationKind(source.getLocationKind())
                .teeth(source.getTeeth().clone())
                .surfaces(source.getSurfaces().clone())
                .position(position++)
                .build());
        }
        itemRepository.flush();
        return toViews(List.of(plan)).get(0);
    }

    /**
     * Ítems de un plan cerrado del mismo paciente para rehacerlo (D6): de un anulado, todos (nunca se realizó nada); de
     * uno abandonado, solo los pendientes (lo realizado no se vuelve a presupuestar). Sin nada que copiar, se rechaza:
     * un borrador vacío es "crear plan".
     */
    private List<TreatmentPlanItem> itemsToCopy(Long patientId, Long copyFromPlanId) {
        TreatmentPlan source = planRepository.findById(copyFromPlanId)
            .filter(p -> p.getPatientId().equals(patientId))
            .filter(p -> p.getStatus() == TreatmentPlanStatus.ANULADO || p.getStatus() == TreatmentPlanStatus.ABANDONADO)
            .orElseThrow(() -> new FieldValidationException("copyFromPlanId",
                "Solo se copia un plan anulado o abandonado de este paciente."));
        List<Long> blockIds = blockRepository.findByPlanIdInOrderByNumberAsc(List.of(source.getId())).stream()
            .map(TreatmentPlanBlock::getId).toList();
        List<TreatmentPlanItem> items = itemRepository.findByBlockIdInOrderByPositionAscIdAsc(blockIds);
        if (source.getStatus() == TreatmentPlanStatus.ABANDONADO) {
            Map<Long, Long> realized = realizedItems(items.stream().map(TreatmentPlanItem::getId).toList());
            items = items.stream().filter(i -> !realized.containsKey(i.getId())).toList();
        }
        if (items.isEmpty()) {
            throw new FieldValidationException("copyFromPlanId",
                source.getStatus() == TreatmentPlanStatus.ABANDONADO
                    ? "El plan abandonado no tiene ítems pendientes para copiar."
                    : "El plan no tiene ítems para copiar.");
        }
        return items;
    }

    // ---- ítems del presupuesto en borrador ----

    public PlanView addItem(Long patientId, Long planId, ItemData data) {
        capacityService.require();
        TreatmentPlan plan = lockDraft(patientId, planId);
        TreatmentPlanBlock block = original(plan);
        TreatmentProcedure procedure = activeProcedure(data.procedureId());
        TreatmentLocation location = data.location().validated();
        itemRepository.saveAndFlush(TreatmentPlanItem.builder()
            .blockId(block.getId())
            .procedureId(procedure.getId())
            .procedureName(procedure.getName())
            .procedureCode(procedure.getCode())
            .price(data.price() != null ? data.price() : procedure.getPrice())
            .locationKind(location.kind())
            .teeth(teeth(location))
            .surfaces(surfaces(location))
            .position((int) itemRepository.countByBlockId(block.getId()))
            .build());
        return toViews(List.of(plan)).get(0);
    }

    public PlanView updateItem(Long patientId, Long planId, Long itemId, ItemData data) {
        capacityService.require();
        TreatmentPlan plan = lockDraft(patientId, planId);
        TreatmentPlanItem item = itemOf(original(plan), itemId);
        TreatmentLocation location = data.location().validated();
        if (!item.getProcedureId().equals(data.procedureId())) {
            TreatmentProcedure procedure = activeProcedure(data.procedureId());
            item.setProcedureId(procedure.getId());
            item.setProcedureName(procedure.getName());
            item.setProcedureCode(procedure.getCode());
            item.setPrice(data.price() != null ? data.price() : procedure.getPrice());
        } else if (data.price() != null) {
            item.setPrice(data.price());
        }
        item.setLocationKind(location.kind());
        item.setTeeth(teeth(location));
        item.setSurfaces(surfaces(location));
        itemRepository.saveAndFlush(item);
        return toViews(List.of(plan)).get(0);
    }

    public PlanView removeItem(Long patientId, Long planId, Long itemId) {
        capacityService.require();
        TreatmentPlan plan = lockDraft(patientId, planId);
        itemRepository.delete(itemOf(original(plan), itemId));
        itemRepository.flush();
        return toViews(List.of(plan)).get(0);
    }

    private TreatmentPlan lockDraft(Long patientId, Long planId) {
        TreatmentPlan plan = lock(patientId, planId);
        if (plan.getStatus() != TreatmentPlanStatus.BORRADOR) {
            throw new PlanTransitionNotAllowedException(plan.getStatus(),
                "El presupuesto solo se edita en borrador; para cambiarlo, anula el plan y cópialo a uno nuevo.");
        }
        return plan;
    }

    private TreatmentPlanItem itemOf(TreatmentPlanBlock block, Long itemId) {
        return itemRepository.findById(itemId)
            .filter(i -> i.getBlockId().equals(block.getId()))
            .orElseThrow(PlanItemNotFoundException::new);
    }

    private TreatmentProcedure activeProcedure(Long procedureId) {
        TreatmentProcedure procedure = procedureRepository.findById(procedureId)
            .orElseThrow(() -> new FieldValidationException("procedureId", "El procedimiento no existe."));
        if (!procedure.isActive()) {
            throw new PlanProcedureInactiveException();
        }
        return procedure;
    }

    // ---- transiciones (D2, D3) ----

    public PlanView present(Long patientId, Long planId) {
        capacityService.require();
        TreatmentPlan plan = lockInState(patientId, planId, TreatmentPlanStatus.BORRADOR, "presentar");
        TreatmentPlanBlock block = original(plan);
        if (itemRepository.countByBlockId(block.getId()) == 0) {
            throw new EmptyBudgetException();
        }
        block.setStatus(TreatmentPlanBlock.PRESENTADO);
        block.setPresentedAt(clock.instant());
        block.setPresentedBy(IdentityContext.get());
        plan.setStatus(TreatmentPlanStatus.PRESENTADO);
        return saveBoth(plan, block);
    }

    public PlanView accept(Long patientId, Long planId) {
        SignerSnapshot signer = capacityService.require();
        TreatmentPlan plan = lockInState(patientId, planId, TreatmentPlanStatus.PRESENTADO, "aceptar");
        TreatmentPlanBlock block = original(plan);
        block.setStatus(TreatmentPlanBlock.ACEPTADO);
        block.setAcceptedAt(clock.instant());
        block.setAcceptedBy(signer.userId());
        block.setSignature(Signature.of(signer));
        block.setApprovedAmount(total(itemRepository.findByBlockIdInOrderByPositionAscIdAsc(List.of(block.getId()))));
        plan.setStatus(TreatmentPlanStatus.ACEPTADO);
        return saveBoth(plan, block);
    }

    public PlanView annul(Long patientId, Long planId, String reason) {
        capacityService.require();
        TreatmentPlan plan = lock(patientId, planId);
        if (plan.getStatus() != TreatmentPlanStatus.BORRADOR && plan.getStatus() != TreatmentPlanStatus.PRESENTADO) {
            throw new PlanTransitionNotAllowedException(plan.getStatus(),
                "Solo se anula un plan en borrador o presentado; uno aceptado se finaliza o se abandona.");
        }
        TreatmentPlanBlock block = original(plan);
        block.setStatus(TreatmentPlanBlock.ANULADO);
        close(plan, TreatmentPlanStatus.ANULADO, blankToNull(reason));
        return saveBoth(plan, block);
    }

    public PlanView finalizePlan(Long patientId, Long planId) {
        capacityService.require();
        TreatmentPlan plan = lockInState(patientId, planId, TreatmentPlanStatus.ACEPTADO, "finalizar");
        PlanView current = toViews(List.of(plan)).get(0);
        int pending = (int) current.blocks().stream().flatMap(b -> b.items().stream())
            .filter(i -> i.progress() == ItemProgress.PENDIENTE).count();
        if (pending > 0) {
            throw new PendingItemsException(pending);
        }
        close(plan, TreatmentPlanStatus.FINALIZADO, null);
        planRepository.saveAndFlush(plan);
        return toViews(List.of(plan)).get(0);
    }

    public PlanView abandon(Long patientId, Long planId, String reason) {
        capacityService.require();
        TreatmentPlan plan = lock(patientId, planId);
        if (plan.getStatus() != TreatmentPlanStatus.ACEPTADO) {
            throw new PlanTransitionNotAllowedException(plan.getStatus(),
                "Solo se abandona un plan aceptado; uno en borrador o presentado se anula.");
        }
        if (reason == null || reason.isBlank()) {
            throw new FieldValidationException("reason", "El motivo del abandono es obligatorio.");
        }
        close(plan, TreatmentPlanStatus.ABANDONADO, reason.strip());
        planRepository.saveAndFlush(plan);
        return toViews(List.of(plan)).get(0);
    }

    private TreatmentPlan lock(Long patientId, Long planId) {
        return planRepository.findForUpdate(planId, patientId).orElseThrow(TreatmentPlanNotFoundException::new);
    }

    private TreatmentPlan lockInState(Long patientId, Long planId, TreatmentPlanStatus expected, String action) {
        TreatmentPlan plan = lock(patientId, planId);
        if (plan.getStatus() != expected) {
            throw new PlanTransitionNotAllowedException(plan.getStatus(),
                "No se puede " + action + " un plan en estado " + plan.getStatus() + ".");
        }
        return plan;
    }

    private void close(TreatmentPlan plan, TreatmentPlanStatus status, String reason) {
        plan.setStatus(status);
        plan.setClosedAt(clock.instant());
        plan.setClosedBy(IdentityContext.get());
        plan.setCloseReason(reason);
    }

    private PlanView saveBoth(TreatmentPlan plan, TreatmentPlanBlock block) {
        planRepository.save(plan);
        blockRepository.save(block);
        planRepository.flush();
        return toViews(List.of(plan)).get(0);
    }

    // ---- realizar un ítem (D4), lo llama el registro de tratamientos ----

    /**
     * Toma el ítem con {@code FOR UPDATE} y exige que sea de un plan aceptado del paciente, del mismo procedimiento y sin
     * tratamiento enlazado sin anular. Se llama dentro de la transacción del registro, después de la capacidad clínica:
     * el orden ítem → comprobación es el mismo que el del trigger de V35.
     */
    public void lockRealizableItem(Long patientId, Long itemId, Long procedureId) {
        TreatmentPlanItem item = itemRepository.findForUpdate(itemId)
            .orElseThrow(() -> new FieldValidationException("planItemId", "El ítem del plan no existe."));
        TreatmentPlanBlock block = blockRepository.findById(item.getBlockId()).orElseThrow();
        TreatmentPlan plan = planRepository.findById(block.getPlanId()).orElseThrow();
        if (!plan.getPatientId().equals(patientId) || plan.getStatus() != TreatmentPlanStatus.ACEPTADO
                || !TreatmentPlanBlock.ACEPTADO.equals(block.getStatus())) {
            throw new PlanItemNotRealizableException();
        }
        if (!item.getProcedureId().equals(procedureId)) {
            throw new FieldValidationException("procedureId", "El procedimiento no coincide con el del ítem del plan.");
        }
        if (!realizedItems(List.of(itemId)).isEmpty()) {
            throw new PlanItemAlreadyRealizedException();
        }
    }

    // ---- vistas y avance derivado (D4) ----

    private List<PlanView> toViews(List<TreatmentPlan> plans) {
        if (plans.isEmpty()) {
            return List.of();
        }
        List<TreatmentPlanBlock> blocks = blockRepository.findByPlanIdInOrderByNumberAsc(
            plans.stream().map(TreatmentPlan::getId).toList());
        List<TreatmentPlanItem> items = itemRepository.findByBlockIdInOrderByPositionAscIdAsc(
            blocks.stream().map(TreatmentPlanBlock::getId).toList());
        Map<Long, Long> realized = realizedItems(items.stream().map(TreatmentPlanItem::getId).toList());
        Map<Long, List<TreatmentPlanItem>> itemsByBlock = items.stream()
            .collect(Collectors.groupingBy(TreatmentPlanItem::getBlockId));
        Map<Long, List<TreatmentPlanBlock>> blocksByPlan = blocks.stream()
            .collect(Collectors.groupingBy(TreatmentPlanBlock::getPlanId));

        List<PlanView> views = new ArrayList<>();
        for (TreatmentPlan plan : plans) {
            boolean withProgress = plan.getStatus().accepted();
            List<BlockView> blockViews = new ArrayList<>();
            BigDecimal approved = BigDecimal.ZERO;
            BigDecimal realizedAmount = BigDecimal.ZERO;
            for (TreatmentPlanBlock block : blocksByPlan.getOrDefault(plan.getId(), List.of())) {
                List<TreatmentPlanItem> blockItems = itemsByBlock.getOrDefault(block.getId(), List.of());
                boolean blockAccepted = TreatmentPlanBlock.ACEPTADO.equals(block.getStatus());
                List<ItemView> itemViews = new ArrayList<>();
                for (TreatmentPlanItem item : blockItems) {
                    Long treatmentId = realized.get(item.getId());
                    ItemProgress progress = withProgress && blockAccepted
                        ? (treatmentId != null ? ItemProgress.REALIZADO : ItemProgress.PENDIENTE) : null;
                    if (progress == ItemProgress.REALIZADO) {
                        realizedAmount = realizedAmount.add(item.getPrice());
                    }
                    itemViews.add(new ItemView(item.getId(), item.getProcedureId(), item.getProcedureName(),
                        item.getProcedureCode(), item.getPrice(), item.getLocationKind(),
                        Arrays.stream(item.getTeeth()).map(Short::intValue).toList(),
                        Arrays.stream(item.getSurfaces()).map(TreatmentPlanService::surface).toList(),
                        item.getPosition(), progress, treatmentId));
                }
                if (blockAccepted) {
                    approved = approved.add(block.getApprovedAmount());
                }
                blockViews.add(new BlockView(block.getId(), block.getNumber(), block.getStatus(), block.getPresentedAt(),
                    block.getPresentedBy(), block.getAcceptedAt(), block.getAcceptedBy(),
                    Signature.read(block.getSignature()), block.getApprovedAmount(), total(blockItems), itemViews));
            }
            views.add(new PlanView(plan.getId(), plan.getPatientId(), plan.getStatus(), plan.getCopiedFromPlanId(),
                plan.getCreatedAt(), plan.getClosedAt(), plan.getClosedBy(), plan.getCloseReason(), blockViews,
                withProgress ? approved : null, withProgress ? realizedAmount : null,
                withProgress ? approved.subtract(realizedAmount) : null));
        }
        return views;
    }

    /** Ítem → tratamiento sin anular que lo realiza (los ítems sin entrada están pendientes). */
    private Map<Long, Long> realizedItems(Collection<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return Map.of();
        }
        List<Treatment> treatments = treatmentRepository.findByPlanItemIdIn(itemIds);
        Set<Long> annulled = new HashSet<>(annulmentRepository
            .findByTreatmentIdIn(treatments.stream().map(Treatment::getId).toList()).stream()
            .map(TreatmentAnnulment::getTreatmentId).toList());
        return treatments.stream()
            .filter(t -> !annulled.contains(t.getId()))
            .collect(Collectors.toMap(Treatment::getPlanItemId, Treatment::getId, (a, b) -> a));
    }

    private TreatmentPlanBlock original(TreatmentPlan plan) {
        return blockRepository.findByPlanIdAndNumber(plan.getId(), ORIGINAL).orElseThrow();
    }

    private Patient requirePatient(Long patientId) {
        return patientRepository.findById(patientId).orElseThrow(PatientNotFoundException::new);
    }

    private static BigDecimal total(List<TreatmentPlanItem> items) {
        return items.stream().map(TreatmentPlanItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Short[] teeth(TreatmentLocation location) {
        return location.teeth().stream().map(Integer::shortValue).toArray(Short[]::new);
    }

    private static String[] surfaces(TreatmentLocation location) {
        return location.surfaces().stream().map(ToothSurface::code).toArray(String[]::new);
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
