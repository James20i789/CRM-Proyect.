package com.jamesrios.crm.dto.request.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.entity.Rubro;
import com.jamesrios.crm.entity.pos.Canal;
import com.jamesrios.crm.entity.pos.MetodoPago;

import jakarta.validation.constraints.*;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record VentaFiltroRequestDTO(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        Rubro rubro,
        Canal canal,
        Estado estado,
        MetodoPago metodoPago,
        Segmento segmento,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate corteSegmento,
        @Size(max = 120) String texto,
        OrdenVenta orden,
        Direccion direccion)
        implements CriteriosVentas {}
