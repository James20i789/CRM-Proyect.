package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.service.pos.ConsultaVentaService;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Salón y cocina")
public class ServicioSalonController {
    private final ConsultaVentaService consulta;

    public ServicioSalonController(ConsultaVentaService consulta) {
        this.consulta = consulta;
    }

    @GetMapping("/mesas")
    public ListaMesaResponseDTO mesas() {
        return consulta.mesas();
    }

    @GetMapping("/comandas")
    public ListaComandaResponseDTO comandas() {
        return consulta.comandas();
    }
}
