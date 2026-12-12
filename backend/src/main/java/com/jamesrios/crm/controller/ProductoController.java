package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.ProductoRequestDTO;
import com.jamesrios.crm.dto.request.ProductoEdicionRequestDTO;
import com.jamesrios.crm.dto.response.ProductoResponseDTO;
import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import org.springdoc.core.annotations.ParameterObject;
import com.jamesrios.crm.service.ProductoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/productos")
@Tag(name = "Productos")
public class ProductoController {
    private final ProductoService servicio;

    public ProductoController(ProductoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Listar registros activos de productos")
    public PaginaResponseDTO<ProductoResponseDTO> listar(@Valid @ParameterObject @ModelAttribute PaginaRequestDTO pagina,
            @RequestParam(required = false) @jakarta.validation.constraints.Size(max = 120) String texto,
            @RequestParam(defaultValue = "false") boolean soloBajo) {
        return servicio.pagina(pagina, texto, soloBajo);
    }

    @GetMapping("/{id}")
    public ProductoResponseDTO consultar(@PathVariable @Positive long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ProductoResponseDTO> crear(@Valid @RequestBody ProductoRequestDTO dto) {
        var respuesta = servicio.crear(dto);
        var ubicacion = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(respuesta.id()).toUri();
        return ResponseEntity.created(ubicacion).body(respuesta);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar la ficha sin modificar las existencias físicas")
    public ProductoResponseDTO reemplazar(@PathVariable @Positive long id,
            @Valid @RequestBody ProductoEdicionRequestDTO dto) {
        return servicio.reemplazar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desactivar un registro de productos")
    public void desactivar(@PathVariable @Positive long id) {
        servicio.desactivar(id);
    }
}
