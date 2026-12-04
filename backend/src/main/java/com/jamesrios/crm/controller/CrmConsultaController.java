package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.service.ConsultaEmpresarialService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/crm")
@Tag(name = "Consultas CRM")
public class CrmConsultaController {
    private final ConsultaEmpresarialService servicio;

    public CrmConsultaController(ConsultaEmpresarialService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/clientes/{id}/perfil-360")
    @Operation(
            summary =
                    "Compras vigentes, consumo, puntos y segmento de un cliente activo al cierre"
                        + " del día local")
    public Perfil360ResponseDTO perfil(
            @PathVariable @Positive long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate corte) {
        return servicio.perfil(id, corte);
    }

    @GetMapping("/segmentacion")
    @Operation(summary = "Segmentación RFM según los umbrales vigentes en Oracle")
    public SegmentacionResponseDTO segmentos(
            @Valid @ParameterObject @ModelAttribute CrmFiltroRequestDTO filtro) {
        return servicio.segmentos(filtro);
    }

    @GetMapping("/alertas")
    @Operation(
            summary = "Clientes en riesgo o con cumpleaños en el mes indicado",
            description =
                    "Sin tipo se incluyen ambos motivos. El mes por defecto es el de la fecha de"
                        + " corte.")
    public AlertasCrmResponseDTO alertas(
            @Valid @ParameterObject @ModelAttribute CrmFiltroRequestDTO filtro,
            @RequestParam(required = false) Alerta tipo,
            @RequestParam(required = false) @Min(1) @Max(12) Integer mes) {
        return servicio.alertas(filtro, tipo, mes);
    }

    @GetMapping("/kpis")
    @Operation(summary = "Clientes por segmento, compras, gasto y ticket promedio ponderado")
    public KpiCrmResponseDTO kpis(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate corte,
            @RequestParam(required = false) Segmento segmento,
            @RequestParam(required = false) @Size(max = 120) String texto) {
        return servicio.kpis(new CrmFiltroRequestDTO(corte, segmento, texto, null, null));
    }
}
