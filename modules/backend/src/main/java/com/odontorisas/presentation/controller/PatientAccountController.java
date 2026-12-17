package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.AnnulPaymentRequest;
import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.PatientAccountResponse;
import com.odontorisas.presentation.dto.PaymentResponse;
import com.odontorisas.presentation.dto.RegisterPaymentRequest;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.billing.PatientAccountService;
import com.odontorisas.service.billing.PatientAccountService.RegisteredPayment;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cuenta del paciente y sus pagos (add-patient-billing design.md D5). Es dato administrativo: la ve y cobra cualquier
 * miembro de la clínica, con o sin capacidad clínica (ADR-0023). Sin {@code PUT}, {@code PATCH} ni {@code DELETE}: un
 * pago no se edita ni se borra, se anula. Un paciente o pago de otra clínica responde 404.
 */
@RestController
@RequestMapping("/patients/{patientId}")
@Tag(name = "patient-billing", description = "Cuenta del paciente, pagos y caja del día")
public class PatientAccountController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final PatientAccountService accountService;

    public PatientAccountController(PatientAccountService accountService) {
        this.accountService = accountService;
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Saldo, cargos y pagos, del más reciente al más antiguo.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PatientAccountResponse.class))),
        @ApiResponse(responseCode = "404", description = "El paciente no existe en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping("/account")
    public PatientAccountResponse getPatientAccount(@PathVariable Long patientId) {
        return PatientAccountResponse.from(accountService.account(patientId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Pago registrado con la fecha de hoy en la clínica y el saldo que quedó.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PaymentResponse.class))),
        @ApiResponse(responseCode = "200", description = "La solicitud ya se había registrado: se devuelve ese pago, sin crear otro.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PaymentResponse.class))),
        @ApiResponse(responseCode = "400", description = "Monto, medio, referencia o identificador inválidos.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "El paciente no existe en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "El identificador ya se usó con otros datos (`/errors/payment-request-reused`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/payments")
    public ResponseEntity<PaymentResponse> registerPayment(@PathVariable Long patientId,
                                                           @Valid @RequestBody RegisterPaymentRequest request) {
        RegisteredPayment registered = accountService.register(patientId, request.toData());
        return ResponseEntity.status(registered.created() ? HttpStatus.CREATED : HttpStatus.OK)
            .body(PaymentResponse.from(registered.payment()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Anulación registrada; el pago deja de contar en el saldo.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PaymentResponse.class))),
        @ApiResponse(responseCode = "400", description = "Motivo vacío o demasiado largo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "403", description = "No es quien lo registró o ya no es el mismo día (`/errors/payment-annulment-forbidden`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "El pago no existe para ese paciente en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "Ya está anulado (`/errors/payment-already-annulled`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/payments/{paymentId}/annulment")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse annulPayment(@PathVariable Long patientId, @PathVariable Long paymentId,
                                        @Valid @RequestBody AnnulPaymentRequest request) {
        return PaymentResponse.from(accountService.annul(patientId, paymentId, request.reason()));
    }
}
