package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatment.TreatmentService.RegisterData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Registrar un tratamiento realizado (add-treatments). El precio es opcional: sin él se copia el del tarifario. Que
 * la fecha no sea futura en la zona de la clínica lo valida el servicio.
 */
public record RegisterTreatmentRequest(
    @NotNull(message = "El procedimiento es obligatorio")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    Long procedureId,

    @NotNull(message = "La fecha de realización es obligatoria")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-30",
        description = "Día clínico, no posterior a hoy en la zona horaria de la clínica.")
    LocalDate performedOn,

    @NotNull(message = "La ubicación es obligatoria")
    @Valid
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    TreatmentLocationRequest location,

    @DecimalMin(value = "0.00", message = "El importe no puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "El importe admite hasta dos decimales")
    @Schema(example = "60.00", description = "En soles (PEN). Sin valor se copia el precio del tarifario.")
    BigDecimal price,

    @Size(max = 1000, message = "La observación admite hasta 1000 caracteres")
    String observation,

    @Schema(description = "Nota de consulta del mismo paciente a la que se enlaza, si la hay.")
    Long consultationNoteId,

    @Schema(description = "Ítem pendiente de un plan aceptado del paciente que este tratamiento realiza, si lo hay. "
        + "Debe tener el mismo procedimiento.")
    Long planItemId) {

    public RegisterData toData() {
        return new RegisterData(procedureId, performedOn, location.toLocation(), price, observation, consultationNoteId,
            planItemId);
    }
}
