package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.response.CatalogoActivoResponseDTO;
import com.jamesrios.crm.service.*;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalogo")
public class CatalogoActivoController {
    private final CatalogoActivoService catalogo;
    private final CacheConsultas cache;

    public CatalogoActivoController(CatalogoActivoService catalogo, CacheConsultas cache) {
        this.catalogo = catalogo;
        this.cache = cache;
    }

    @GetMapping("/activo")
    public CatalogoActivoResponseDTO activo() {
        return cache.obtener("catalogo", "", CatalogoActivoResponseDTO.class, catalogo::consultar);
    }
}
