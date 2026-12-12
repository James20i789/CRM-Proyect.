package com.jamesrios.crm.dto.response.pos;

/** La venta contiene la respuesta original del registro, si Oracle ya lo confirmó. */
public record ConfirmacionVentaResponseDTO(boolean registrada, VentaResponseDTO venta) {}
