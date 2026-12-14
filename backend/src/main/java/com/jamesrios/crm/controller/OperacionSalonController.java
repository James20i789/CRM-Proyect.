package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.pos.VentaEstadoRequestDTO;
import com.jamesrios.crm.dto.response.pos.OperacionSalonDTO.*;
import com.jamesrios.crm.entity.pos.EstadoServicio;
import com.jamesrios.crm.service.pos.*;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class OperacionSalonController {
    private final SalonService salon;
    private final ConsultaVentaService consulta;
    private final ComandoPosService comandos;
    private final VentaService ventas;

    public OperacionSalonController(
            SalonService salon,
            ConsultaVentaService consulta,
            ComandoPosService comandos,
            VentaService ventas) {
        this.salon = salon;
        this.consulta = consulta;
        this.comandos = comandos;
        this.ventas = ventas;
    }

    @GetMapping("/salon/caja")
    public CajaActual caja() {
        return salon.cajaActual();
    }

    @GetMapping("/salon/clientes")
    @Operation(summary = "Listar clientes del POS o consultar el saldo actual de un cliente por ID")
    public Clientes clientes(@RequestParam(required = false) @Positive Long clienteId) {
        return salon.clientes(clienteId);
    }

    @GetMapping("/salon/entregas")
    public Entregas entregas() {
        return salon.entregas();
    }

    @GetMapping("/cocina/comandas")
    public Comandas comandas() {
        return new Comandas(consulta.comandas().items().stream().map(Comanda::de).toList());
    }

    @PatchMapping("/cocina/comandas/{id}/estado")
    @PreAuthorize("#dto.estado().name() == 'EN_PREPARACION' or #dto.estado().name() == 'LISTO'")
    public EstadoPedido preparar(
            @PathVariable @Positive long id,
            @Valid @RequestBody VentaEstadoRequestDTO dto,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return avanzar(id, dto, clave);
    }

    @PatchMapping("/salon/pedidos/{id}/entrega")
    public EstadoPedido entregar(
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return avanzar(id, new VentaEstadoRequestDTO(EstadoServicio.ENTREGADO), clave);
    }

    private EstadoPedido avanzar(long id, VentaEstadoRequestDTO dto, String clave) {
        return comandos.ejecutar(
                clave,
                "SALON_ESTADO/" + id,
                dto,
                200,
                EstadoPedido.class,
                () -> {
                    var venta = ventas.avanzar(id, dto);
                    return new EstadoPedido(venta.id(), venta.estadoServicio());
                });
    }
}
