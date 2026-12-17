package com.odontorisas.presentation.dto;

import com.odontorisas.service.billing.PatientAccountService.AccountView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** La cuenta del paciente: saldo, cargos y pagos, cada lista del más reciente al más antiguo. */
public record PatientAccountResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Cargos menos pagos, sin anulados: positivo = debe, negativo = a favor del paciente.")
    BigDecimal balance,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PatientChargeResponse> charges,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PaymentResponse> payments) {

    public static PatientAccountResponse from(AccountView v) {
        return new PatientAccountResponse(v.balance(), v.charges().stream().map(PatientChargeResponse::from).toList(),
            v.payments().stream().map(PaymentResponse::from).toList());
    }
}
