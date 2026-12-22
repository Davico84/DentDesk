package com.odontorisas.service.subscription;

import com.odontorisas.common.SubscriptionState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** "Estado de la suscripción según la fecha" y "Desde cuándo cubre un periodo", con las fechas de la spec. */
class SubscriptionPolicyTest {

    private static final LocalDate TRIAL_END = LocalDate.of(2027, 3, 30);

    @ParameterizedTest
    @CsvSource({
        "2027-03-01, TRIAL", "2027-03-30, TRIAL", // último día, inclusive
        "2027-03-31, GRACE", "2027-04-06, GRACE", // primer y séptimo día de gracia
        "2027-04-07, READ_ONLY", "2028-01-01, READ_ONLY"})
    void without_periods_the_trial_is_followed_by_grace_and_read_only(LocalDate today, SubscriptionState expected) {
        assertThat(SubscriptionPolicy.stateOn(today, TRIAL_END, TRIAL_END)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "2027-03-30, TRIAL", // ya pagó, pero la prueba sigue
        "2027-03-31, ACTIVE", "2027-04-29, ACTIVE",
        "2027-04-30, GRACE", "2027-05-06, GRACE", "2027-05-07, READ_ONLY"})
    void a_period_extends_the_coverage(LocalDate today, SubscriptionState expected) {
        LocalDate coveredUntil = SubscriptionPolicy.coveredUntil(TRIAL_END, LocalDate.of(2027, 4, 29));
        assertThat(SubscriptionPolicy.stateOn(today, TRIAL_END, coveredUntil)).isEqualTo(expected);
    }

    @Test
    void the_coverage_never_ends_before_the_trial() {
        assertThat(SubscriptionPolicy.coveredUntil(TRIAL_END, null)).isEqualTo(TRIAL_END);
        assertThat(SubscriptionPolicy.coveredUntil(TRIAL_END, TRIAL_END.minusDays(5))).isEqualTo(TRIAL_END);
    }

    @ParameterizedTest
    @CsvSource({
        "2027-03-10, 2027-03-31", // en la prueba: pagar antes no pierde días
        "2027-04-04, 2027-03-31", // en gracia: a continuación
        "2027-04-06, 2027-03-31", // último día de gracia
        "2027-04-07, 2027-04-07", // en solo lectura: desde hoy
        "2027-04-20, 2027-04-20"})
    void a_new_period_starts_next_to_the_last_one_or_today_if_read_only(LocalDate today, LocalDate expected) {
        assertThat(SubscriptionPolicy.nextPeriodStart(today, TRIAL_END)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "2027-03-31, 1, 2027-04-29", "2027-04-20, 1, 2027-05-19", "2027-04-01, 12, 2028-03-31",
        "2027-01-31, 1, 2027-02-27", // febrero no tiene 31
        "2028-01-31, 1, 2028-02-28", // bisiesto: 29 de febrero menos un día
        "2028-02-29, 12, 2029-02-27"})
    void a_period_lasts_complete_months(LocalDate from, int months, LocalDate expected) {
        assertThat(SubscriptionPolicy.endOfMonths(from, months)).isEqualTo(expected);
    }

    @Test
    void a_courtesy_counts_its_first_day() {
        assertThat(SubscriptionPolicy.endOfDays(LocalDate.of(2027, 3, 31), 15)).isEqualTo("2027-04-14");
    }

    @ParameterizedTest
    @CsvSource({"2027-03-22, false", "2027-03-23, true", "2027-03-30, true", "2027-03-31, false"})
    void it_warns_from_seven_days_before_until_the_last_day(LocalDate today, boolean expected) {
        assertThat(SubscriptionPolicy.expiresSoon(today, TRIAL_END)).isEqualTo(expected);
    }

    /** 23:30 del 30 de marzo en Perú ya es 31 en UTC, la zona del servidor. */
    @Test
    void today_is_the_day_in_peru() {
        assertThat(todayAt("2027-03-31T04:30:00Z")).isEqualTo("2027-03-30");
        assertThat(todayAt("2027-03-31T05:00:00Z")).isEqualTo("2027-03-31");
    }

    private static LocalDate todayAt(String instant) {
        return new PeruToday(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)).date();
    }
}
