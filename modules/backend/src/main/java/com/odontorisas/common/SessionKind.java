package com.odontorisas.common;

/**
 * Tipo de sesión de un token de refresco (add-platform-console design.md D1): la de una clínica o la de la
 * plataforma. Un token de un tipo nunca renueva ni cierra una sesión del otro.
 */
public enum SessionKind {
    CLINIC,
    PLATFORM
}
