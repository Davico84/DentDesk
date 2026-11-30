package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatment.TreatmentProcedureService.ProcedureData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Alta o edición de un procedimiento del tarifario (add-treatments). El código es opcional: vacío o en blanco
 * equivale a sin código.
 */
public record ProcedureRequest(
    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre admite hasta 150 caracteres")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Obturación simple")
    String name,

    @Size(max = 30, message = "El código admite hasta 30 caracteres")
    @Schema(example = "D2140")
    String code,

    @NotNull(message = "El precio es obligatorio")
    @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "El precio admite hasta dos decimales")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "80.00", description = "En soles (PEN)")
    BigDecimal price) {

    public ProcedureData toData() {
        return new ProcedureData(name, code, price);
    }
}
