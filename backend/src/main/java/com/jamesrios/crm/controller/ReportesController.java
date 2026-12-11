package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Agrupacion;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.service.ConsultaEmpresarialService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springdoc.core.annotations.ParameterObject;
import com.jamesrios.crm.service.CacheConsultas;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reportes")
@Tag(name = "Reportes")
public class ReportesController {
    private final ConsultaEmpresarialService servicio;

    private final CacheConsultas cache;

    public ReportesController(ConsultaEmpresarialService servicio, CacheConsultas cache) {
        this.cache = cache;
        this.servicio = servicio;
    }

    @GetMapping("/resumen-ventas")
    @Operation(
            summary = "Ventas e importe anulado por fecha del cobro original",
            description =
                    "Desde inclusivo y hasta exclusivo en la zona del negocio. El filtro de método"
                        + " selecciona tickets completos.")
    public ResumenVentasResponseDTO resumen(
            @Valid @ParameterObject @ModelAttribute ReporteFiltroRequestDTO filtro,
            @RequestParam(defaultValue = "DIA") Agrupacion agrupacion) {
        if (filtro.segmento() != null && filtro.corteSegmento() == null) return servicio.resumen(filtro, agrupacion);
        return cache.obtener("resumen", java.util.List.of(filtro, agrupacion), ResumenVentasResponseDTO.class,
                () -> servicio.resumen(filtro, agrupacion));
    }

    @GetMapping("/top-productos")
    @Operation(
            summary = "Unidades de productos individuales y componentes de combos cobrados",
            description =
                    "Usa las cantidades congeladas al vender. Orden descendente por unidades.")
    public TopProductosResponseDTO productos(
            @Valid @ParameterObject @ModelAttribute ReporteFiltroRequestDTO filtro) {
        return servicio.productos(filtro);
    }

    @GetMapping("/metodos-pago")
    @Operation(
            summary = "Importes aplicados por medio y cantidad de tickets distintos",
            description = "Los importes excluyen vuelto y ventas anuladas.")
    public MetodosPagoResponseDTO pagos(
            @Valid @ParameterObject @ModelAttribute ReporteFiltroRequestDTO filtro) {
        return servicio.pagos(filtro);
    }

    @GetMapping("/stock-bajo")
    @Operation(summary = "Productos activos con existencias iguales o inferiores al mínimo")
    public StockBajoResponseDTO stock(
            @Valid @ParameterObject @ModelAttribute StockFiltroRequestDTO filtro) {
        return servicio.stock(filtro);
    }
}
