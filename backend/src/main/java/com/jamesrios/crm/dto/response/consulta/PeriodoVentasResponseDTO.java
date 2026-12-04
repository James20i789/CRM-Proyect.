package com.jamesrios.crm.dto.response.consulta;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PeriodoVentasResponseDTO(
        LocalDate periodo,
        long ventas,
        BigDecimal ingreso,
        BigDecimal subtotal,
        BigDecimal impuesto,
        BigDecimal descuento,
        BigDecimal ticketPromedio,
        long ventasAnuladas,
        BigDecimal importeAnulado) {}
