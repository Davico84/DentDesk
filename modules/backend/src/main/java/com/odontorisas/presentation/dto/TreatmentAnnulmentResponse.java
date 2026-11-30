package com.odontorisas.presentation.dto;

import com.odontorisas.service.treatment.TreatmentService.AnnulmentView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Anulación de un tratamiento: motivo, quién anuló con su credencial de ese momento y cuándo. */
public record TreatmentAnnulmentResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long signedByUserId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SignerResponse signer,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant annulledAt) {

    public static TreatmentAnnulmentResponse from(AnnulmentView a) {
        return a == null ? null
            : new TreatmentAnnulmentResponse(a.reason(), a.signedByUserId(), SignerResponse.from(a.signer()),
                a.annulledAt());
    }
}
