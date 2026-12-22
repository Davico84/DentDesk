package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.AnnulSubscriptionPeriodRequest;
import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.GrantSubscriptionCourtesyRequest;
import com.odontorisas.presentation.dto.PlanListPriceRequest;
import com.odontorisas.presentation.dto.PlatformOrganizationSubscriptionResponse;
import com.odontorisas.presentation.dto.PlatformSubscriptionDetailResponse;
import com.odontorisas.presentation.dto.PlatformSubscriptionPeriodResponse;
import com.odontorisas.presentation.dto.RegisterSubscriptionPaymentRequest;
import com.odontorisas.presentation.dto.SubscriptionPlanResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.subscription.PlatformSubscriptionService;
import com.odontorisas.service.subscription.SubscriptionViews.RegisteredPeriod;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Suscripciones de todas las clínicas, para el administrador de plataforma (add-subscriptions D7). Se opera con
 * {@code scripts/clinic-subscription.ps1}. Un periodo no se edita ni se borra: se anula.
 */
@RestController
@RequestMapping("/platform")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "platform-subscriptions", description = "Suscripciones de las clínicas, para la plataforma")
public class PlatformSubscriptionController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final PlatformSubscriptionService service;

    public PlatformSubscriptionController(PlatformSubscriptionService service) {
        this.service = service;
    }

    /** De la que vence antes a la que vence después. */
    @GetMapping("/organizations")
    public List<PlatformOrganizationSubscriptionResponse> listOrganizationSubscriptions() {
        return service.organizations().stream().map(PlatformOrganizationSubscriptionResponse::from).toList();
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Estado y periodos de la clínica.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionDetailResponse.class))),
        @ApiResponse(responseCode = "404", description = "La clínica no existe (`/errors/organization-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping("/organizations/{organizationId}/subscription")
    public PlatformSubscriptionDetailResponse getOrganizationSubscription(@PathVariable Long organizationId) {
        return PlatformSubscriptionDetailResponse.from(service.organization(organizationId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Pago registrado, con las fechas que cubre.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionPeriodResponse.class))),
        @ApiResponse(responseCode = "200", description = "La solicitud ya se había registrado: se devuelve ese periodo, sin crear otro.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionPeriodResponse.class))),
        @ApiResponse(responseCode = "400", description = "Datos inválidos, transferencia futura o plan que no se ofrece.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "La clínica no existe (`/errors/organization-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "El identificador ya se usó con otros datos (`/errors/subscription-request-reused`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/organizations/{organizationId}/subscription/payments")
    public ResponseEntity<PlatformSubscriptionPeriodResponse> registerSubscriptionPayment(
            @PathVariable Long organizationId, @Valid @RequestBody RegisterSubscriptionPaymentRequest request) {
        return registered(service.registerPayment(organizationId, request.toData()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Días otorgados, con las fechas que cubren.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionPeriodResponse.class))),
        @ApiResponse(responseCode = "200", description = "La solicitud ya se había registrado: se devuelve ese periodo, sin crear otro.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionPeriodResponse.class))),
        @ApiResponse(responseCode = "400", description = "Días fuera de rango o sin motivo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "La clínica no existe (`/errors/organization-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "El identificador ya se usó con otros datos (`/errors/subscription-request-reused`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/organizations/{organizationId}/subscription/courtesies")
    public ResponseEntity<PlatformSubscriptionPeriodResponse> grantSubscriptionCourtesy(
            @PathVariable Long organizationId, @Valid @RequestBody GrantSubscriptionCourtesyRequest request) {
        return registered(service.grantCourtesy(organizationId, request.toData()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Periodo anulado: deja de cubrir de inmediato.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PlatformSubscriptionPeriodResponse.class))),
        @ApiResponse(responseCode = "400", description = "Motivo vacío o demasiado largo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "La clínica o el periodo no existen.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "No es el último vigente (`/errors/subscription-period-not-last`) o ya está anulado "
                + "(`/errors/subscription-period-already-annulled`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/organizations/{organizationId}/subscription/periods/{periodId}/annulment")
    @ResponseStatus(HttpStatus.CREATED)
    public PlatformSubscriptionPeriodResponse annulSubscriptionPeriod(
            @PathVariable Long organizationId, @PathVariable Long periodId,
            @Valid @RequestBody AnnulSubscriptionPeriodRequest request) {
        return PlatformSubscriptionPeriodResponse.from(service.annul(organizationId, periodId, request.reason()));
    }

    @GetMapping("/plans")
    public List<SubscriptionPlanResponse> listSubscriptionPlans() {
        return service.plans().stream().map(SubscriptionPlanResponse::from).toList();
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Precio fijado; los pagos ya registrados conservan su monto.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = SubscriptionPlanResponse.class))),
        @ApiResponse(responseCode = "400", description = "Precio cero, negativo o con más de dos decimales.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "El plan no existe (`/errors/subscription-plan-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PutMapping("/plans/{planCode}/list-price")
    public SubscriptionPlanResponse setPlanListPrice(@PathVariable String planCode,
                                                     @Valid @RequestBody PlanListPriceRequest request) {
        return SubscriptionPlanResponse.from(service.setListPrice(planCode, request.listPrice()));
    }

    private static ResponseEntity<PlatformSubscriptionPeriodResponse> registered(RegisteredPeriod registered) {
        return ResponseEntity.status(registered.created() ? HttpStatus.CREATED : HttpStatus.OK)
            .body(PlatformSubscriptionPeriodResponse.from(registered.period()));
    }
}
