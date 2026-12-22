package com.odontorisas.service.subscription;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * El único "hoy" de las suscripciones: el día en Perú, no el de la zona de cada clínica ni el del servidor, que en
 * producción es UTC (add-subscriptions D2). El plazo es del contrato con Dentdesk.
 */
@Component
public class PeruToday {

    private static final ZoneId PERU = ZoneId.of("America/Lima");

    private final Clock clock;

    public PeruToday(Clock clock) {
        this.clock = clock;
    }

    LocalDate date() {
        return LocalDate.now(clock.withZone(PERU));
    }

    Instant instant() {
        return clock.instant();
    }
}
