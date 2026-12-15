package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.service.AuthService;
import com.jamesrios.crm.service.pos.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cajas")
@Tag(name = "Caja")
public class CajaController {
    private final CajaService cajas;
    private final ComandoPosService comandos;
    private final AuthService auth;

    public CajaController(CajaService cajas, ComandoPosService comandos, AuthService auth) {
        this.cajas = cajas;
        this.comandos = comandos;
        this.auth = auth;
    }

    // La huella incluye la caja de destino aunque se repita el mismo importe y motivo.
    private record AccionCaja(long cajaId, Object datos) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CajaResponseDTO abrir(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody CajaAperturaRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "APERTURA/" + auth.cuenta(jwt).id(),
                dto,
                201,
                CajaResponseDTO.class,
                () -> cajas.abrir(dto));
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

    @GetMapping("/movimientos/confirmacion")
    @Operation(summary = "Consultar un movimiento manual propio sin repetir el asiento")
    public ConfirmacionMovimientoResponseDTO confirmacion(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return comandos.confirmacionMovimiento(clave, auth.cuenta(jwt).id());
    }

    @PostMapping("/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoCajaResponseDTO manual(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody MovimientoCajaRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                ComandoPosService.movimientoManual(auth.cuenta(jwt).id()),
                new AccionCaja(id, dto),
                201,
                MovimientoCajaResponseDTO.class,
                () -> cajas.manual(id, dto));
    }

    @PostMapping("/{id}/cierre")
    @Operation(summary = "Cerrar con la revisión del libro leída antes del arqueo",
            description = "Si cambió el libro, prevalece 409 LIBRO_MODIFICADO. Con la revisión vigente, "
                    + "un efectivo esperado negativo impide el cierre con 409 EFECTIVO_ESPERADO_NEGATIVO. "
                    + "La caja sigue abierta. Concilie los movimientos y consulte de nuevo el libro antes de contar.")
    public ArqueoResponseDTO cerrar(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody CajaCierreRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "ARQUEO/" + auth.cuenta(jwt).id(),
                new AccionCaja(id, dto),
                200,
                ArqueoResponseDTO.class,
                () -> cajas.cerrar(id, dto));
    }
}
