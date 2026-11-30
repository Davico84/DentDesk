package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.AnnulTreatmentRequest;
import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.PatientTreatmentsResponse;
import com.odontorisas.presentation.dto.RegisterTreatmentRequest;
import com.odontorisas.presentation.dto.TreatmentResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.treatment.TreatmentService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tratamientos realizados del paciente (add-treatments design.md D7). Todo es dato clínico: leer, registrar y anular
 * exigen capacidad clínica en la clínica activa (403 con el motivo, ADR-0016 D3). Sin {@code PUT}, {@code PATCH} ni
 * {@code DELETE}: un tratamiento no se edita ni se borra, se anula (D2). Un paciente o tratamiento de otra clínica
 * responde 404.
 */
@RestController
@RequestMapping("/patients/{patientId}/treatments")
@Tag(name = "treatments", description = "Tratamientos realizados del paciente")
public class TreatmentController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final TreatmentService treatmentService;

    public TreatmentController(TreatmentService treatmentService) {
        this.treatmentService = treatmentService;
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Tratamientos del paciente (o solo los de una nota), del más "
            + "reciente al más antiguo; los anulados se distinguen y no suman al total.",
            content = @Content(mediaType = "application/json",
                schema = @Schema(implementation = PatientTreatmentsResponse.class))),
        @ApiResponse(responseCode = "403", description = "Sin capacidad clínica (`/errors/clinical-capacity-required`, con "
            + "`reason` y, si venció, `expiredOn`). Nunca se devuelve una lista parcial.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "El paciente no existe en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping
    public PatientTreatmentsResponse listTreatments(@PathVariable Long patientId,
                                          @RequestParam(required = false) Long consultationNoteId) {
        return PatientTreatmentsResponse.from(treatmentService.list(patientId, consultationNoteId));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = TreatmentResponse.class))),
        @ApiResponse(responseCode = "403", description = "Sin capacidad clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "No existe para ese paciente en la clínica "
            + "(`/errors/treatment-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping("/{id}")
    public TreatmentResponse getTreatment(@PathVariable Long patientId, @PathVariable Long id) {
        return TreatmentResponse.from(treatmentService.get(patientId, id));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Tratamiento registrado, firmado con la credencial de quien lo "
            + "registra.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentResponse.class))),
        @ApiResponse(responseCode = "400", description = "Campos obligatorios ausentes, importe inválido, fecha futura en "
            + "la zona de la clínica, ubicación incoherente, o procedimiento o nota inexistentes o de otro paciente.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "403", description = "Sin capacidad clínica (`/errors/clinical-capacity-required`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "El paciente no existe en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "Historia Clínica no sellada "
            + "(`/errors/clinical-history-not-completed`), paciente inactivo (`/errors/patient-inactive`) o "
            + "procedimiento desactivado (`/errors/procedure-inactive`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TreatmentResponse registerTreatment(@PathVariable Long patientId,
                                      @Valid @RequestBody RegisterTreatmentRequest request) {
        return TreatmentResponse.from(treatmentService.register(patientId, request.toData()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Anulación registrada; el tratamiento se muestra ANULADO.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TreatmentResponse.class))),
        @ApiResponse(responseCode = "400", description = "Motivo vacío o demasiado largo.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "403", description = "Sin capacidad clínica, o no es quien registró el tratamiento "
            + "(`/errors/treatment-not-author`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "404", description = "No existe para ese paciente en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "Ya está anulado (`/errors/treatment-already-annulled`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{id}/annulment")
    @ResponseStatus(HttpStatus.CREATED)
    public TreatmentResponse annulTreatment(@PathVariable Long patientId, @PathVariable Long id,
                                   @Valid @RequestBody AnnulTreatmentRequest request) {
        return TreatmentResponse.from(treatmentService.annul(patientId, id, request.reason()));
    }
}
