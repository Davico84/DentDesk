package com.odontorisas.treatment;

import com.odontorisas.common.ToothSurface;
import com.odontorisas.service.treatment.InvalidTreatmentException;
import com.odontorisas.service.treatment.TreatmentLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.odontorisas.common.ToothSurface.INCISAL;
import static com.odontorisas.common.ToothSurface.MESIAL;
import static com.odontorisas.common.ToothSurface.OCLUSAL;
import static com.odontorisas.common.TreatmentLocationKind.GENERAL;
import static com.odontorisas.common.TreatmentLocationKind.TOOTH;
import static com.odontorisas.common.TreatmentLocationKind.TOOTH_RANGE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Scenarios de "Ubicación del tratamiento en la boca" (add-treatments tarea 3.2). */
class TreatmentLocationTest {

    private static TreatmentLocation location(com.odontorisas.common.TreatmentLocationKind kind, List<Integer> teeth,
                                              List<ToothSurface> surfaces) {
        return new TreatmentLocation(kind, teeth, surfaces);
    }

    private static void assertRejected(TreatmentLocation location, String field) {
        assertThatThrownBy(location::validated)
            .isInstanceOf(InvalidTreatmentException.class)
            .satisfies(e -> assertThat(((InvalidTreatmentException) e).getField()).isEqualTo(field));
    }

    @Test
    void a_general_treatment_has_no_teeth_nor_surfaces() {
        TreatmentLocation general = location(GENERAL, null, null).validated();

        assertThat(general.teeth()).isEmpty();
        assertThat(general.surfaces()).isEmpty();
    }

    @Test
    void a_tooth_with_surfaces() {
        TreatmentLocation tooth = location(TOOTH, List.of(16), List.of(MESIAL, OCLUSAL)).validated();

        assertThat(tooth.teeth()).containsExactly(16);
        assertThat(tooth.surfaces()).containsExactly(MESIAL, OCLUSAL);
    }

    @Test
    void a_whole_tooth_without_surfaces() {
        assertThat(location(TOOTH, List.of(21), List.of()).validated().surfaces()).isEmpty();
    }

    @Test
    void a_surface_that_does_not_apply_to_the_tooth_is_rejected() {
        assertRejected(location(TOOTH, List.of(11), List.of(OCLUSAL)), "location.surfaces");
        assertRejected(location(TOOTH, List.of(16), List.of(INCISAL)), "location.surfaces");
    }

    @Test
    void a_repeated_surface_is_rejected() {
        assertRejected(location(TOOTH, List.of(16), List.of(MESIAL, MESIAL)), "location.surfaces");
    }

    @Test
    void a_range_keeps_its_order() {
        assertThat(location(TOOTH_RANGE, List.of(16, 14, 15), null).validated().teeth()).containsExactly(16, 14, 15);
    }

    @Test
    void incoherent_locations_are_rejected() {
        assertRejected(location(TOOTH_RANGE, List.of(14), null), "location");
        assertRejected(location(TOOTH_RANGE, List.of(14, 15, 14), null), "location");
        assertRejected(location(TOOTH_RANGE, List.of(14, 15), List.of(MESIAL)), "location");
        assertRejected(location(TOOTH_RANGE, List.of(14, 19), null), "location.teeth");
        assertRejected(location(TOOTH, List.of(49), null), "location.teeth");
        assertRejected(location(TOOTH, List.of(16, 17), null), "location");
        assertRejected(location(TOOTH, List.of(), null), "location");
        assertRejected(location(GENERAL, List.of(16), null), "location");
        assertRejected(location(GENERAL, null, List.of(MESIAL)), "location");
        assertRejected(location(null, null, null), "location.kind");
    }

    @Test
    void a_primary_tooth_is_valid() {
        assertThat(location(TOOTH, List.of(85), null).validated().teeth()).containsExactly(85);
    }
}
