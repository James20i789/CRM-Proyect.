package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Segmento;

import java.math.BigDecimal;

public record SegmentoClienteResponseDTO(
        long clienteId,
        String nombre,
        String telefono,
        Segmento segmento,
        Long recenciaDias,
        long comprasVentana,
        BigDecimal gastoVentana) {}
