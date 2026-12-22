package com.odontorisas.infra.config;

import com.odontorisas.infra.security.SubscriptionReadOnlyInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Aplica la regla de solo lectura a todas las rutas, sin patrones: lo exceptuado se decide en un solo lugar. */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final SubscriptionReadOnlyInterceptor readOnlyInterceptor;

    public WebMvcConfig(SubscriptionReadOnlyInterceptor readOnlyInterceptor) {
        this.readOnlyInterceptor = readOnlyInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(readOnlyInterceptor);
    }
}
