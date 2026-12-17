package com.odontorisas.presentation.dto;

import com.odontorisas.service.billing.CashRegisterService.CashRegisterView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** La caja de un día: pagos, totales sin anulados y, aparte, las anulaciones de pagos de días anteriores. */
public record CashRegisterResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate date,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "En soles (PEN).") BigDecimal total,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Solo los medios con pagos sin anular ese día.")
    List<CashMethodTotalResponse> totalsByMethod,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CashPaymentResponse> payments,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
        description = "Pagos de días anteriores anulados ese día. No se restan del total.")
    List<CashPaymentResponse> previousDayAnnulments) {

    public static CashRegisterResponse from(CashRegisterView v) {
        return new CashRegisterResponse(v.date(), v.total(),
            v.totalsByMethod().entrySet().stream()
                .map(e -> new CashMethodTotalResponse(e.getKey(), e.getValue())).toList(),
            v.payments().stream().map(CashPaymentResponse::from).toList(),
            v.previousDayAnnulments().stream().map(CashPaymentResponse::from).toList());
    }
}
