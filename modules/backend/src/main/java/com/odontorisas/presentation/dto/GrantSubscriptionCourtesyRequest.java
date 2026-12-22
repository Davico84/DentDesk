package com.odontorisas.presentation.dto;

import com.odontorisas.service.subscription.PlatformSubscriptionService.CourtesyData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Días sin cobro para una clínica, con motivo obligatorio (add-subscriptions). */
public record GrantSubscriptionCourtesyRequest(
    @NotNull(message = "Los días son obligatorios")
    @Min(value = 1, message = "Los días van de 1 a 365")
    @Max(value = 365, message = "Los días van de 1 a 365")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "15")
    Integer days,

    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 500, message = "El motivo admite hasta 500 caracteres")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Extensión de la prueba")
    String reason,

    @NotNull(message = "El identificador de la solicitud es obligatorio")
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Identifica la solicitud: al reenviarla con los mismos datos se devuelve el periodo ya registrado.")
    UUID requestId) {

    public CourtesyData toData() {
        return new CourtesyData(days, reason, requestId);
    }
}
