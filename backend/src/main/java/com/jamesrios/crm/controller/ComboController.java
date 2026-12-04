package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.ComboRequestDTO;
import com.jamesrios.crm.dto.response.ComboResponseDTO;
import com.jamesrios.crm.dto.response.ListaComboResponseDTO;
import com.jamesrios.crm.service.ComboService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/combos")
@Tag(name = "Combos")
public class ComboController {
    private final ComboService servicio;

    public ComboController(ComboService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Listar registros activos de combos")
    public ListaComboResponseDTO listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public ComboResponseDTO consultar(@PathVariable @Positive long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ComboResponseDTO> crear(@Valid @RequestBody ComboRequestDTO dto) {
        var respuesta = servicio.crear(dto);
        var ubicacion = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(respuesta.id()).toUri();
        return ResponseEntity.created(ubicacion).body(respuesta);
    }

    @PutMapping("/{id}")
    public ComboResponseDTO reemplazar(@PathVariable @Positive long id, @Valid @RequestBody ComboRequestDTO dto) {
        return servicio.reemplazar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desactivar un registro de combos")
    public void desactivar(@PathVariable @Positive long id) {
        servicio.desactivar(id);
    }
}
