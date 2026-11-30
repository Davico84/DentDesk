package com.odontorisas.presentation.dto;

import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocationKind;
import com.odontorisas.service.treatment.TreatmentLocation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Ubicación del tratamiento (add-treatments design.md D1). La coherencia entre {@code kind}, piezas y superficies la
 * valida el servicio, que conoce las superficies aplicables a cada pieza.
 */
public record TreatmentLocationRequest(
    @NotNull(message = "La ubicación es obligatoria")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "TOOTH")
    TreatmentLocationKind kind,

    @Size(max = 32, message = "Demasiadas piezas")
    @Schema(description = "Números FDI: uno para TOOTH, dos o más en orden para TOOTH_RANGE, ninguno para GENERAL.")
    List<Integer> teeth,

    @Size(max = 7, message = "Demasiadas superficies")
    @Schema(description = "Solo con TOOTH; deben aplicar a la pieza.")
    List<ToothSurface> surfaces) {

    public TreatmentLocation toLocation() {
        return new TreatmentLocation(kind, teeth, surfaces);
    }
}
