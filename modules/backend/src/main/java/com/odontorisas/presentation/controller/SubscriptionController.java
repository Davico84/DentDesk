package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.SubscriptionAccessResponse;
import com.odontorisas.presentation.dto.SubscriptionDetailResponse;
import com.odontorisas.service.subscription.SubscriptionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * La suscripción de la clínica de la sesión (add-subscriptions D7), solo de consulta. Son dos recursos y no uno con
 * campos según el rol: así el contrato dice la verdad y un {@code MEMBER} no recibe fechas ni montos.
 */
@RestController
@RequestMapping("/organizations/me/subscription")
@Tag(name = "subscriptions", description = "Suscripción de la clínica a Dentdesk")
public class SubscriptionController {

    private final SubscriptionService service;

    public SubscriptionController(SubscriptionService service) {
        this.service = service;
    }

    @GetMapping
    public SubscriptionAccessResponse getSubscriptionAccess() {
        return SubscriptionAccessResponse.from(service.currentAccess());
    }

    @GetMapping("/detail")
    @PreAuthorize("hasRole('ADMIN')")
    public SubscriptionDetailResponse getSubscriptionDetail() {
        return SubscriptionDetailResponse.from(service.currentDetail());
    }
}
