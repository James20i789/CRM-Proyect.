package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Segmento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record KpiCrmResponseDTO(
        LocalDate corte,
        String moneda,
        long clientes,
        long conCompras,
        long sinCompras,
        long compras,
        BigDecimal gasto,
        BigDecimal ticketPromedio,
        Map<Segmento, Long> clientesPorSegmento) {}
