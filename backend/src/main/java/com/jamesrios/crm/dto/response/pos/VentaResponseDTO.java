package com.jamesrios.crm.dto.response.pos;

import com.jamesrios.crm.entity.pos.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record VentaResponseDTO(
        long id,
        long cajaId,
        Long clienteId,
        Canal canal,
        Modalidad modalidad,
        Long mesaId,
        String direccionEntrega,
        String estado,
        EstadoServicio estadoServicio,
        String estadoCobro,
        Instant apertura,
        Instant fechaCobro,
        String ticket,
        String moneda,
        BigDecimal tasaImpuesto,
        BigDecimal bruto,
        BigDecimal descuento,
        BigDecimal subtotal,
        BigDecimal impuesto,
        BigDecimal total,
        BigDecimal vuelto,
        String motivoAnulacion,
        List<VentaDetalleResponseDTO> detalles,
        List<VentaPagoResponseDTO> pagos) {}
