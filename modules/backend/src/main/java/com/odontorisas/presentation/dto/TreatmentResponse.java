package com.odontorisas.presentation.dto;

import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.service.treatment.TreatmentService.TreatmentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Un tratamiento realizado, con su estado derivado y, si está anulado, su anulación (add-treatments design.md D7). */
public record TreatmentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long patientId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long procedureId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Nombre copiado del tarifario al registrar.")
    String procedureName,
    @Schema(description = "Código copiado del tarifario al registrar, si lo tenía.") String procedureCode,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal price,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate performedOn,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TreatmentLocationKind locationKind,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Integer> teeth,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ToothSurface> surfaces,
    String observation,
    Long consultationNoteId,
    @Schema(description = "Ítem del plan que este tratamiento realiza, si lo hay.") Long planItemId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long signedByUserId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SignerResponse signer,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant registeredAt,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"REGISTRADO", "ANULADO"}) String status,
    TreatmentAnnulmentResponse annulment) {

    public static TreatmentResponse from(TreatmentView v) {
        return new TreatmentResponse(v.id(), v.patientId(), v.procedureId(), v.procedureName(), v.procedureCode(),
            v.price(), v.performedOn(), v.locationKind(), v.teeth(), v.surfaces(), v.observation(),
            v.consultationNoteId(), v.planItemId(), v.signedByUserId(), SignerResponse.from(v.signer()), v.registeredAt(),
            v.annulled() ? "ANULADO" : "REGISTRADO", TreatmentAnnulmentResponse.from(v.annulment()));
    }
}
