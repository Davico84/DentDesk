package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatmentplan.TreatmentPlanService.ItemData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Agregar o editar un ítem del presupuesto en borrador. Sin precio se copia el del tarifario. */
public record TreatmentPlanItemRequest(
    @NotNull(message = "El procedimiento es obligatorio")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    Long procedureId,

    @NotNull(message = "La ubicación es obligatoria")
    @Valid
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    TreatmentLocationRequest location,

    @DecimalMin(value = "0.00", message = "El importe no puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "El importe admite hasta dos decimales")
    @Schema(description = "En soles (PEN). Sin valor se copia el precio del tarifario.")
    BigDecimal price) {

    public ItemData toData() {
        return new ItemData(procedureId, location.toLocation(), price);
    }
}
