package com.odontorisas.service.treatment;

import com.odontorisas.common.FdiTooth;
import com.odontorisas.common.ToothSurface;
import com.odontorisas.common.TreatmentLocationKind;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ubicación de un tratamiento en la boca (add-treatments design.md D1, "Ubicación del tratamiento en la boca"):
 * {@code GENERAL} sin piezas ni superficies; {@code TOOTH} con una pieza FDI válida y superficies opcionales,
 * aplicables a esa pieza y sin repetir; {@code TOOTH_RANGE} con dos o más piezas FDI válidas y distintas, en el
 * orden dado, sin superficies. Lo que la base también comprueba (V34) se repite aquí para responder un 400 con el
 * campo; que la superficie aplique a la pieza lo sabe solo este código ({@link FdiTooth#applicableSurfaces}).
 */
public record TreatmentLocation(TreatmentLocationKind kind, List<Integer> teeth, List<ToothSurface> surfaces) {

    public TreatmentLocation {
        teeth = teeth == null ? List.of() : List.copyOf(teeth);
        surfaces = surfaces == null ? List.of() : List.copyOf(surfaces);
    }

    /**
     * Valida la ubicación.
     *
     * @throws InvalidTreatmentException con el campo {@code location} si no es coherente
     */
    public TreatmentLocation validated() {
        if (kind == null) {
            throw new InvalidTreatmentException("location.kind", "La ubicación es obligatoria.");
        }
        switch (kind) {
            case GENERAL -> {
                if (!teeth.isEmpty() || !surfaces.isEmpty()) {
                    throw invalid("Un tratamiento general no lleva piezas ni superficies.");
                }
            }
            case TOOTH -> {
                if (teeth.size() != 1) {
                    throw invalid("Un tratamiento en una pieza lleva exactamente una pieza.");
                }
                int tooth = requireValidTooth(teeth.get(0));
                Set<ToothSurface> applicable = FdiTooth.applicableSurfaces(tooth);
                Set<ToothSurface> seen = EnumSet.noneOf(ToothSurface.class);
                for (ToothSurface surface : surfaces) {
                    if (surface == null || !applicable.contains(surface)) {
                        throw new InvalidTreatmentException("location.surfaces",
                            "La superficie " + label(surface) + " no aplica a la pieza " + tooth + ".");
                    }
                    if (!seen.add(surface)) {
                        throw new InvalidTreatmentException("location.surfaces",
                            "La superficie " + label(surface) + " está repetida.");
                    }
                }
            }
            case TOOTH_RANGE -> {
                if (teeth.size() < 2) {
                    throw invalid("Un rango lleva al menos dos piezas.");
                }
                if (!surfaces.isEmpty()) {
                    throw invalid("Un rango no lleva superficies.");
                }
                Set<Integer> seen = new HashSet<>();
                for (Integer tooth : teeth) {
                    if (!seen.add(requireValidTooth(tooth))) {
                        throw invalid("La pieza " + tooth + " está repetida dentro del rango.");
                    }
                }
            }
        }
        return this;
    }

    private static int requireValidTooth(Integer tooth) {
        if (tooth == null || !FdiTooth.isValid(tooth)) {
            throw new InvalidTreatmentException("location.teeth", "La pieza " + tooth + " no es un número FDI válido.");
        }
        return tooth;
    }

    private static String label(ToothSurface surface) {
        return surface == null ? "vacía" : surface.name().toLowerCase();
    }

    private static InvalidTreatmentException invalid(String message) {
        return new InvalidTreatmentException("location", message);
    }
}
