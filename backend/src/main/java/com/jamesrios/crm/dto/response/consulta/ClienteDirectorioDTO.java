package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Segmento;

import java.time.LocalDate;

public record ClienteDirectorioDTO(
        long id,
        String nombre,
        String telefono,
        String documento,
        LocalDate cumpleanos,
        String direccion,
        String preferencias,
        boolean activo,
        Segmento segmento) {}
