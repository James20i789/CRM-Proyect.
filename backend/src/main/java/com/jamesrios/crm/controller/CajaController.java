package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.service.pos.*;

import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cajas")
@Tag(name = "Caja")
public class CajaController {
    private final CajaService cajas;
    private final ComandoPosService comandos;

    public CajaController(CajaService cajas, ComandoPosService comandos) {
        this.cajas = cajas;
        this.comandos = comandos;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CajaResponseDTO abrir(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody CajaAperturaRequestDTO dto) {
        return comandos.ejecutar(
                clave, "ABRIR_CAJA", dto, 201, CajaResponseDTO.class, () -> cajas.abrir(dto));
    }

    @GetMapping
    public ListaCajaResponseDTO listar() {
        return cajas.listar();
    }

    @GetMapping("/abierta")
    public CajaResponseDTO abierta() {
        return cajas.abierta();
    }

    @GetMapping("/{id}")
    public CajaResponseDTO consultar(@PathVariable @Positive long id) {
        return cajas.consultar(id);
    }

    @GetMapping("/{id}/movimientos")
    public ListaMovimientoCajaResponseDTO movimientos(@PathVariable @Positive long id) {
        return cajas.movimientos(id);
    }

    @PostMapping("/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoCajaResponseDTO manual(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody MovimientoCajaRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "MOVIMIENTO/" + id,
                dto,
                201,
                MovimientoCajaResponseDTO.class,
                () -> cajas.manual(id, dto));
    }

    @PostMapping("/{id}/cierre")
    public ArqueoResponseDTO cerrar(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody CajaCierreRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "CIERRE/" + id,
                dto,
                200,
                ArqueoResponseDTO.class,
                () -> cajas.cerrar(id, dto));
    }
}
