package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.CategoriaRequestDTO;
import com.jamesrios.crm.dto.response.CategoriaResponseDTO;
import com.jamesrios.crm.dto.response.ListaCategoriaResponseDTO;
import com.jamesrios.crm.service.CategoriaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/categorias")
@Tag(name = "Categorías")
public class CategoriaController {
    private final CategoriaService servicio;

    public CategoriaController(CategoriaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Listar registros activos de categorías")
    public ListaCategoriaResponseDTO listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public CategoriaResponseDTO consultar(@PathVariable @Positive long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CategoriaResponseDTO> crear(@Valid @RequestBody CategoriaRequestDTO dto) {
        var respuesta = servicio.crear(dto);
        var ubicacion = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(respuesta.id()).toUri();
        return ResponseEntity.created(ubicacion).body(respuesta);
    }

    @PutMapping("/{id}")
    public CategoriaResponseDTO reemplazar(@PathVariable @Positive long id, @Valid @RequestBody CategoriaRequestDTO dto) {
        return servicio.reemplazar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desactivar un registro de categorías")
    public void desactivar(@PathVariable @Positive long id) {
        servicio.desactivar(id);
    }
}
