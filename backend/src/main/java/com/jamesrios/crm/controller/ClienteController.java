package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.ClienteRequestDTO;
import com.jamesrios.crm.dto.response.ClienteResponseDTO;
import com.jamesrios.crm.dto.response.ListaClienteResponseDTO;
import com.jamesrios.crm.service.ClienteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/clientes")
@Tag(name = "Clientes")
public class ClienteController {
    private final ClienteService servicio;

    public ClienteController(ClienteService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Listar registros activos de clientes")
    public ListaClienteResponseDTO listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public ClienteResponseDTO consultar(@PathVariable @Positive long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ClienteResponseDTO> crear(@Valid @RequestBody ClienteRequestDTO dto) {
        var respuesta = servicio.crear(dto);
        var ubicacion = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(respuesta.id()).toUri();
        return ResponseEntity.created(ubicacion).body(respuesta);
    }

    @PutMapping("/{id}")
    public ClienteResponseDTO reemplazar(@PathVariable @Positive long id, @Valid @RequestBody ClienteRequestDTO dto) {
        return servicio.reemplazar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desactivar un registro de clientes")
    public void desactivar(@PathVariable @Positive long id) {
        servicio.desactivar(id);
    }
}
