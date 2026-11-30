package com.odontorisas.service.staff;

import com.odontorisas.common.ClinicalCapacityState;
import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Firmar exige capacidad clínica en la clínica activa (403). Lleva el motivo ({@code reason}) y, si la
 * habilitación venció, la fecha ({@code expiredOn}), para que el cliente explique por qué no se puede
 * firmar ({@code update-staff-professional-credential} design.md D3).
 */
public class ClinicalCapacityRequiredException extends BusinessException {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClinicalCapacityState reason;
    private final LocalDate expiredOn;

    public ClinicalCapacityRequiredException(ClinicalCapacityState reason, LocalDate licensedUntil) {
        this(reason, licensedUntil, message(reason, licensedUntil));
    }

    private ClinicalCapacityRequiredException(ClinicalCapacityState reason, LocalDate licensedUntil, String message) {
        super(message, HttpStatus.FORBIDDEN, "clinical-capacity-required");
        this.reason = reason;
        this.expiredOn = reason == ClinicalCapacityState.EXPIRED ? licensedUntil : null;
    }

    /**
     * Leer dato clínico sin capacidad clínica (add-treatments design.md D4, ADR-0016 D3): mismo {@code 403} y
     * motivo que la firma, con un mensaje que habla de ver, no de firmar.
     */
    public static ClinicalCapacityRequiredException toRead(ClinicalCapacityState reason, LocalDate licensedUntil) {
        String message = switch (reason) {
            case INACTIVE_MEMBERSHIP -> "Tu cuenta está inactiva en esta clínica: no puedes ver datos clínicos.";
            case REVOKED -> "La clínica retiró tu capacidad clínica: no puedes ver datos clínicos.";
            case NO_CREDENTIAL -> "Para ver datos clínicos, declara tu credencial profesional.";
            case EXPIRED -> "Tu habilitación venció el " + DATE.format(licensedUntil)
                + ": renueva tu credencial profesional para ver datos clínicos.";
            case ENABLED -> throw new IllegalArgumentException("ENABLED no es un motivo de rechazo.");
        };
        return new ClinicalCapacityRequiredException(reason, licensedUntil, message);
    }

    private static String message(ClinicalCapacityState reason, LocalDate licensedUntil) {
        return switch (reason) {
            case INACTIVE_MEMBERSHIP -> "Tu cuenta está inactiva en esta clínica: no puedes firmar actos clínicos.";
            case REVOKED -> "La clínica retiró tu capacidad clínica: no puedes firmar actos clínicos.";
            case NO_CREDENTIAL -> "Para firmar actos clínicos, declara tu credencial profesional.";
            case EXPIRED -> "Tu habilitación venció el " + DATE.format(licensedUntil)
                + ": renueva tu credencial profesional para firmar.";
            case ENABLED -> throw new IllegalArgumentException("ENABLED no es un motivo de rechazo.");
        };
    }

    public ClinicalCapacityState getReason() {
        return reason;
    }

    public LocalDate getExpiredOn() {
        return expiredOn;
    }
}
