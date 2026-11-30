package com.odontorisas.service.treatment;

import com.odontorisas.persistence.entity.TreatmentProcedure;
import com.odontorisas.persistence.repository.TreatmentProcedureRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

/**
 * Tarifario de la clínica (add-treatments design.md D1, D7). Lo consulta cualquier miembro (dato administrativo,
 * ADR-0016 D2); lo escribe solo el {@code ADMIN}, que el controlador exige. Un procedimiento se desactiva, nunca se
 * borra. La unicidad de nombre y código la garantizan los índices de V34: se traduce su violación, así dos altas
 * simultáneas con el mismo nombre terminan en un {@code 409}, no en un {@code 500}.
 */
@Service
@Transactional
public class TreatmentProcedureService {

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String NAME_INDEX = "ux_treatment_procedure_org_name";
    private static final String CODE_INDEX = "ux_treatment_procedure_org_code";

    private final TreatmentProcedureRepository repository;

    public TreatmentProcedureService(TreatmentProcedureRepository repository) {
        this.repository = repository;
    }

    /** Datos de un procedimiento, ya validados en el DTO (nombre no vacío, precio ≥ 0 con dos decimales). */
    public record ProcedureData(String name, String code, BigDecimal price) {}

    public record ProcedureView(Long id, String name, String code, BigDecimal price, boolean active) {
        static ProcedureView of(TreatmentProcedure p) {
            return new ProcedureView(p.getId(), p.getName(), p.getCode(), p.getPrice(), p.isActive());
        }
    }

    @Transactional(readOnly = true)
    public List<ProcedureView> search(String query, boolean activeOnly) {
        return repository.search(likePattern(query), activeOnly).stream().map(ProcedureView::of).toList();
    }

    @Transactional(readOnly = true)
    public ProcedureView get(Long id) {
        return ProcedureView.of(find(id));
    }

    public ProcedureView create(ProcedureData data) {
        TreatmentProcedure procedure = TreatmentProcedure.builder().build();
        apply(procedure, data);
        return ProcedureView.of(saveGuardingUniqueness(procedure));
    }

    public ProcedureView update(Long id, ProcedureData data) {
        TreatmentProcedure procedure = find(id);
        apply(procedure, data);
        return ProcedureView.of(saveGuardingUniqueness(procedure));
    }

    public ProcedureView setActive(Long id, boolean active) {
        TreatmentProcedure procedure = find(id);
        procedure.setActive(active);
        return ProcedureView.of(repository.saveAndFlush(procedure));
    }

    private TreatmentProcedure find(Long id) {
        return repository.findById(id).orElseThrow(ProcedureNotFoundException::new);
    }

    private static void apply(TreatmentProcedure procedure, ProcedureData data) {
        procedure.setName(data.name().strip());
        procedure.setCode(blankToNull(data.code()));
        procedure.setPrice(data.price());
    }

    private TreatmentProcedure saveGuardingUniqueness(TreatmentProcedure procedure) {
        try {
            return repository.saveAndFlush(procedure);
        } catch (DataIntegrityViolationException e) {
            String violated = violatedUniqueIndex(e);
            if (NAME_INDEX.equals(violated)) {
                throw new ProcedureNameTakenException();
            }
            if (CODE_INDEX.equals(violated)) {
                throw new ProcedureCodeTakenException();
            }
            throw e;
        }
    }

    /** Nombre del índice único violado, o {@code null} si la causa no es una violación de unicidad. */
    private static String violatedUniqueIndex(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                String message = String.valueOf(sql.getMessage());
                if (message.contains(NAME_INDEX)) {
                    return NAME_INDEX;
                }
                if (message.contains(CODE_INDEX)) {
                    return CODE_INDEX;
                }
            }
        }
        return null;
    }

    /** Vacío o en blanco = sin código ({@code null}): la base no admite {@code ''}. */
    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /** Texto de búsqueda en minúsculas con los comodines de {@code LIKE} escapados con {@code !}. */
    private static String likePattern(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        return query.strip().toLowerCase(Locale.ROOT)
            .replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
