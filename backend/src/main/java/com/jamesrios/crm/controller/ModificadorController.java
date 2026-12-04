package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.ModificadorRequestDTO;
import com.jamesrios.crm.dto.response.ModificadorResponseDTO;
import com.jamesrios.crm.dto.response.ListaModificadorResponseDTO;
import com.jamesrios.crm.service.ModificadorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/modificadores")
@Tag(name = "Modificadores")
public class ModificadorController {
    private final ModificadorService servicio;

    public ModificadorController(ModificadorService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Listar registros activos de modificadores")
    public ListaModificadorResponseDTO listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public ModificadorResponseDTO consultar(@PathVariable @Positive long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ModificadorResponseDTO> crear(@Valid @RequestBody ModificadorRequestDTO dto) {
        var respuesta = servicio.crear(dto);
        var ubicacion = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(respuesta.id()).toUri();
        return ResponseEntity.created(ubicacion).body(respuesta);
    }

    @PutMapping("/{id}")
    public ModificadorResponseDTO reemplazar(@PathVariable @Positive long id, @Valid @RequestBody ModificadorRequestDTO dto) {
        return servicio.reemplazar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desactivar un registro de modificadores")
    public void desactivar(@PathVariable @Positive long id) {
        servicio.desactivar(id);
    }
}
