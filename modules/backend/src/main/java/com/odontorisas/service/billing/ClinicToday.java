package com.odontorisas.service.billing;

import com.odontorisas.common.OrganizationContext;
import com.odontorisas.persistence.entity.OrganizationSettings;
import com.odontorisas.persistence.repository.OrganizationSettingsRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** El momento actual y su día en la zona de la clínica activa: de ahí salen la fecha del pago y la caja (D1). */
@Component
public class ClinicToday {

    private final OrganizationSettingsRepository settingsRepository;
    private final Clock clock;

    public ClinicToday(OrganizationSettingsRepository settingsRepository, Clock clock) {
        this.settingsRepository = settingsRepository;
        this.clock = clock;
    }

    /** Un mismo instante y su día: leídos juntos, no pueden caer a un lado y otro de la medianoche. */
    record Moment(Instant instant, LocalDate date) {}

    Moment now() {
        Instant instant = clock.instant();
        return new Moment(instant, LocalDate.ofInstant(instant, zone()));
    }

    private ZoneId zone() {
        return ZoneId.of(settingsRepository.findById(OrganizationContext.get())
            .map(OrganizationSettings::getTimezone)
            .orElse(OrganizationSettings.DEFAULT_TIMEZONE));
    }
}
