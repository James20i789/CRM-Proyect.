package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Segmento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record Perfil360ResponseDTO(
        long clienteId,
        String nombre,
        String telefono,
        String documento,
        LocalDate cumpleanos,
        String direccion,
        String preferencias,
        LocalDate corte,
        String moneda,
        Segmento segmento,
        long compras,
        BigDecimal totalGastado,
        BigDecimal ticketPromedio,
        Instant ultimaCompra,
        BigDecimal intervaloMedioDias,
        Long recenciaDias,
        long comprasVentana,
        BigDecimal gastoVentana,
        long saldoPuntos,
        List<CompraCrmResponseDTO> historial,
        List<ConsumoResponseDTO> productosMasConsumidos) {}
