package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Agrupacion;

import java.math.BigDecimal;
import java.util.List;

public record ResumenVentasResponseDTO(
        String moneda,
        Agrupacion agrupacion,
        long ventas,
        BigDecimal ingreso,
        BigDecimal subtotal,
        BigDecimal impuesto,
        BigDecimal descuento,
        BigDecimal ticketPromedio,
        long ventasAnuladas,
        BigDecimal importeAnulado,
        List<PeriodoVentasResponseDTO> periodos) {}
