package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.CashRegisterResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.billing.CashRegisterService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** La caja del día, solo para el {@code ADMIN} de la clínica (add-patient-billing design.md D5). */
@RestController
@RequestMapping("/cash-register")
@Tag(name = "patient-billing", description = "Cuenta del paciente, pagos y caja del día")
@PreAuthorize("hasRole('ADMIN')")
public class CashRegisterController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final CashRegisterService cashRegisterService;

    public CashRegisterController(CashRegisterService cashRegisterService) {
        this.cashRegisterService = cashRegisterService;
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Pagos de la fecha (hoy si no se indica), con sus totales sin anulados.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = CashRegisterResponse.class))),
        @ApiResponse(responseCode = "400", description = "Fecha futura o mal formada.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class)))
    })
    @GetMapping
    public CashRegisterResponse getCashRegister(@RequestParam(required = false) LocalDate date) {
        return CashRegisterResponse.from(cashRegisterService.forDate(date));
    }
}
