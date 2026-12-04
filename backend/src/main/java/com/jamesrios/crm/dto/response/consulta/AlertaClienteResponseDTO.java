package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Alerta;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Segmento;

import java.time.LocalDate;

public record AlertaClienteResponseDTO(
        long clienteId,
        String nombre,
        String telefono,
        LocalDate cumpleanos,
        Segmento segmento,
        Alerta tipo) {}
