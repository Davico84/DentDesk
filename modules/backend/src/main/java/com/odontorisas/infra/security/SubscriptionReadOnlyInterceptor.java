package com.odontorisas.infra.security;

import com.odontorisas.common.OrganizationContext;
import com.odontorisas.service.subscription.SubscriptionReadOnlyException;
import com.odontorisas.service.subscription.SubscriptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Rechaza toda escritura de una clínica en solo lectura, <b>por defecto</b> (add-subscriptions D5, ADR-0024 D2): un
 * endpoint nuevo no tiene que acordarse de nada. Las excepciones viven en {@link ReadOnlyExemptions}.
 *
 * <p>Interceptor y no filtro: corre después de la autenticación (el {@code 401} gana) y antes de la validación y del
 * rol, y su excepción la convierte {@code GlobalExceptionHandler}. Sin organización en el contexto deja pasar: son las
 * peticiones sin token y las de la plataforma.
 */
@Component
public class SubscriptionReadOnlyInterceptor implements HandlerInterceptor {

    private final SubscriptionService subscriptions;

    public SubscriptionReadOnlyInterceptor(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                             @NonNull Object handler) {
        Long organizationId = OrganizationContext.get();
        if (organizationId == null) {
            return true;
        }
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String route = pattern == null ? null : pattern.toString();
        if (!ReadOnlyExemptions.allows(HttpMethod.valueOf(request.getMethod()), route)
            && subscriptions.isReadOnly(organizationId)) {
            throw new SubscriptionReadOnlyException();
        }
        return true;
    }
}
