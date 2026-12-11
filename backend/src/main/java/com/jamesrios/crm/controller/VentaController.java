package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.response.consulta.*;

import com.jamesrios.crm.service.ConsultaEmpresarialService;
import org.springdoc.core.annotations.ParameterObject;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.service.pos.*;

import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ventas")
@Tag(name = "Ventas")
public class VentaController {
    private final VentaService ventas;
    private final ConsultaVentaService consulta;
    private final ComandoPosService comandos;
    private final ConsultaEmpresarialService consultas;

    public VentaController(
            VentaService ventas, ConsultaVentaService consulta, ComandoPosService comandos, ConsultaEmpresarialService consultas) {
        this.consultas = consultas;
        this.ventas = ventas;
        this.consulta = consulta;
        this.comandos = comandos;
    }

    @GetMapping
    public PaginaResponseDTO<VentaResponseDTO> listar(@Valid @ParameterObject @ModelAttribute VentaFiltroRequestDTO filtro,
            @Valid @ParameterObject @ModelAttribute PaginaRequestDTO pagina) {
        return consultas.ventas(filtro, pagina);
    }

    @GetMapping("/{id}")
    public VentaResponseDTO consultar(@PathVariable @Positive long id) {
        return consulta.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @org.springframework.security.access.prepost.PreAuthorize("!hasRole('MESERO_VENDEDOR') or (#dto.cabecera().modalidad().name() == 'AL_ENTREGAR' and #dto.pagos().isEmpty())")
    public VentaResponseDTO registrar(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaRequestDTO dto) {
        return comandos.ejecutar(
                clave, "REGISTRAR", dto, 201, VentaResponseDTO.class, () -> ventas.registrar(dto));
    }

    @PostMapping("/{id}/cobro")
    public VentaResponseDTO cobrar(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaCobroRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "COBRO/" + id,
                dto,
                200,
                VentaResponseDTO.class,
                () -> ventas.cobrar(id, dto));
    }

    @PatchMapping("/{id}/estado")
    public VentaResponseDTO avanzar(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaEstadoRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "ESTADO/" + id,
                dto,
                200,
                VentaResponseDTO.class,
                () -> ventas.avanzar(id, dto));
    }

    @PostMapping("/{id}/anulacion")
    public VentaResponseDTO anular(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaAnulacionRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "ANULACION/" + id,
                dto,
                200,
                VentaResponseDTO.class,
                () -> ventas.anular(id, dto));
    }
}
