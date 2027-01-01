package com.odontorisas.presentation.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Los largos máximos son los de {@code organizations.name} (VARCHAR(120)) e {@code invitations.email}
 * (VARCHAR(254)): un correo válido más largo no llega a la base (add-platform-console design.md D6).
 */
public record PlatformOrganizationRequest(
    @NotBlank @Size(min = 2, max = 120) String organizationName,
    @NotBlank @Email @Size(max = 254) String adminEmail) {}
