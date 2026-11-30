package com.odontorisas.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Anular un tratamiento con motivo obligatorio (add-treatments). */
public record AnnulTreatmentRequest(
    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 500, message = "El motivo admite hasta 500 caracteres")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Pieza equivocada")
    String reason) {
}
