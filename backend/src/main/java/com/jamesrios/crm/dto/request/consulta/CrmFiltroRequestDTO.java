package com.jamesrios.crm.dto.request.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;

import jakarta.validation.constraints.*;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record CrmFiltroRequestDTO(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate corte,
        Segmento segmento,
        @Size(max = 120) String texto,
        OrdenCrm orden,
        Direccion direccion) {}
