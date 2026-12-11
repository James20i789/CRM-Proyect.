package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.NegocioConfigRequestDTO;
import com.jamesrios.crm.dto.response.ApiErrorResponseDTO;
import com.jamesrios.crm.dto.response.NegocioConfigResponseDTO;
import com.jamesrios.crm.service.NegocioConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import com.jamesrios.crm.service.CacheConsultas;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/configuracion-negocio")
@Tag(name = "Configuración del negocio")
@ApiResponse(responseCode = "404", description = "Falta el perfil inicial",
        content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class)))
@ApiResponse(responseCode = "503", description = "Oracle indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class)))
public class NegocioConfigController {
    private final NegocioConfigService configuracion;

    private final CacheConsultas cache;

    public NegocioConfigController(NegocioConfigService configuracion, CacheConsultas cache) {
        this.cache = cache;
        this.configuracion = configuracion;
    }

    @GetMapping
    @Operation(summary = "Consultar la configuración vigente")
    @ApiResponse(responseCode = "200", description = "Configuración vigente", useReturnTypeSchema = true)
    public NegocioConfigResponseDTO consultar() {
        return cache.obtener("configuracion", "", NegocioConfigResponseDTO.class, configuracion::consultar);
    }

    @PutMapping
    @Operation(summary = "Reemplazar el perfil y las equivalencias de puntos")
    @ApiResponse(responseCode = "200", description = "Configuración actualizada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Solicitud inválida",
            content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class)))
    public NegocioConfigResponseDTO reemplazar(@Valid @RequestBody NegocioConfigRequestDTO dto) {
        return configuracion.reemplazar(dto);
    }
}
