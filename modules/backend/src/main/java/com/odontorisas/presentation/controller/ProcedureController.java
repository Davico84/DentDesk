package com.odontorisas.presentation.controller;

import com.odontorisas.presentation.dto.ApiProblem;
import com.odontorisas.presentation.dto.ProcedureRequest;
import com.odontorisas.presentation.dto.ProcedureResponse;
import com.odontorisas.presentation.dto.ValidationProblem;
import com.odontorisas.service.treatment.TreatmentProcedureService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Tarifario de la organización activa (add-treatments design.md D7). Lo consulta cualquier miembro (dato
 * administrativo, ADR-0016 D2); lo escribe solo el {@code ADMIN}. Un procedimiento de otra clínica responde 404. El
 * 401 y el 403 de rol los inyecta {@code OpenApiErrorsConfig}.
 */
@RestController
@RequestMapping("/procedures")
@Tag(name = "procedures", description = "Tarifario de procedimientos de la clínica")
public class ProcedureController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final TreatmentProcedureService procedureService;

    public ProcedureController(TreatmentProcedureService procedureService) {
        this.procedureService = procedureService;
    }

    @ApiResponse(responseCode = "200", description = "Procedimientos de la clínica por nombre; `q` busca en nombre o "
        + "código sin distinguir mayúsculas y `activeOnly` deja fuera los desactivados.",
        content = @Content(mediaType = "application/json",
            array = @ArraySchema(schema = @Schema(implementation = ProcedureResponse.class))))
    @GetMapping
    public List<ProcedureResponse> listProcedures(@RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "false") boolean activeOnly) {
        return procedureService.search(q, activeOnly).stream().map(ProcedureResponse::from).toList();
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = ProcedureResponse.class))),
        @ApiResponse(responseCode = "404", description = "No existe en la clínica (`/errors/procedure-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @GetMapping("/{id}")
    public ProcedureResponse getProcedure(@PathVariable Long id) {
        return ProcedureResponse.from(procedureService.get(id));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Procedimiento creado, activo.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProcedureResponse.class))),
        @ApiResponse(responseCode = "400", description = "Nombre vacío, precio ausente, negativo o con más de dos "
            + "decimales.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "409", description = "Nombre (`/errors/procedure-name-taken`) o código "
            + "(`/errors/procedure-code-taken`) ya usados en la clínica, sin distinguir mayúsculas.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProcedureResponse createProcedure(@Valid @RequestBody ProcedureRequest request) {
        return ProcedureResponse.from(procedureService.create(request.toData()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Procedimiento actualizado; rige para los tratamientos que se "
            + "registren desde ahora.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProcedureResponse.class))),
        @ApiResponse(responseCode = "400", description = "Campos inválidos.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ValidationProblem.class))),
        @ApiResponse(responseCode = "404", description = "No existe en la clínica (`/errors/procedure-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class))),
        @ApiResponse(responseCode = "409", description = "Nombre o código ya usados en la clínica.",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProcedureResponse updateProcedure(@PathVariable Long id, @Valid @RequestBody ProcedureRequest request) {
        return ProcedureResponse.from(procedureService.update(id, request.toData()));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Procedimiento desactivado: deja de ofrecerse para registrar.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProcedureResponse.class))),
        @ApiResponse(responseCode = "404", description = "No existe en la clínica (`/errors/procedure-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ProcedureResponse deactivateProcedure(@PathVariable Long id) {
        return ProcedureResponse.from(procedureService.setActive(id, false));
    }

    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Procedimiento reactivado.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProcedureResponse.class))),
        @ApiResponse(responseCode = "404", description = "No existe en la clínica (`/errors/procedure-not-found`).",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ApiProblem.class)))
    })
    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ProcedureResponse reactivateProcedure(@PathVariable Long id) {
        return ProcedureResponse.from(procedureService.setActive(id, true));
    }
}
