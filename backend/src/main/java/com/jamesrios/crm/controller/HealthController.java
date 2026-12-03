package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.response.ApiErrorResponseDTO;
import com.jamesrios.crm.dto.response.HealthResponseDTO;
import com.jamesrios.crm.service.HealthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {
    private final HealthService health;

    public HealthController(HealthService health) {
        this.health = health;
    }

    @GetMapping
    @Operation(summary = "Verificar la conexión ejecutando una consulta en Oracle", tags = "Salud")
    @ApiResponse(responseCode = "200", description = "Oracle respondió", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "503", description = "Oracle indisponible",
            content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class)))
    public HealthResponseDTO verificar() {
        return health.verificar();
    }
}
