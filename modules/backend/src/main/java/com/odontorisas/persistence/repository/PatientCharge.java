package com.odontorisas.persistence.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lo único que la cuenta del paciente puede saber de un tratamiento (ADR-0023 D1). Lista cerrada: agregar un dato exige
 * un ADR. La consulta selecciona solo estas columnas, así que lo clínico no llega ni a memoria.
 */
public record PatientCharge(LocalDate performedOn, String procedureName, String procedureCode, BigDecimal price,
                            String dentistName, boolean annulled) {
}
