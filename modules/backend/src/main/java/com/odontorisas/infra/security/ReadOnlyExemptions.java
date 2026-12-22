package com.odontorisas.infra.security;

import org.springframework.http.HttpMethod;

import java.util.Map;
import java.util.Set;

/**
 * Escrituras permitidas a una clínica en solo lectura (add-subscriptions D5): la sesión y los datos de la propia
 * persona. Es la <b>única</b> lista de excepciones; todo lo que no está aquí queda bloqueado, también lo que se agregue
 * después.
 *
 * <p>Método y ruta <b>exactos, sin comodines</b>: con {@code /auth/**}, un endpoint nuevo bajo {@code /auth} nacería
 * exceptuado sin que nadie lo decidiera. Las rutas públicas también figuran, porque el cliente manda su token en todas
 * las peticiones y entonces sí hay clínica en el contexto.
 */
public final class ReadOnlyExemptions {

    /** Ruta tal como la declara el controller → métodos exceptuados. */
    public static final Map<String, Set<HttpMethod>> ROUTES = Map.ofEntries(
        Map.entry("/auth/login", Set.of(HttpMethod.POST)),
        Map.entry("/auth/register", Set.of(HttpMethod.POST)),
        Map.entry("/auth/refresh", Set.of(HttpMethod.POST)),
        Map.entry("/auth/logout", Set.of(HttpMethod.POST)),
        Map.entry("/auth/invitations/validate", Set.of(HttpMethod.POST)),
        Map.entry("/auth/invitations/verify", Set.of(HttpMethod.POST)),
        Map.entry("/auth/password", Set.of(HttpMethod.POST)),
        Map.entry("/auth/password-recovery", Set.of(HttpMethod.POST)),
        Map.entry("/auth/password-reset", Set.of(HttpMethod.POST)),
        Map.entry("/auth/password-reset/check", Set.of(HttpMethod.POST)),
        Map.entry("/me/profile", Set.of(HttpMethod.PATCH)),
        Map.entry("/me/professional-credential", Set.of(HttpMethod.PUT)));

    private static final Set<HttpMethod> READS = Set.of(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.OPTIONS);

    private ReadOnlyExemptions() {
    }

    public static boolean isRead(HttpMethod method) {
        return READS.contains(method);
    }

    /** Si una clínica en solo lectura puede llamar a esa operación. Sin ruta conocida, no. */
    public static boolean allows(HttpMethod method, String routePattern) {
        return isRead(method)
            || (routePattern != null && ROUTES.getOrDefault(routePattern, Set.of()).contains(method));
    }
}
