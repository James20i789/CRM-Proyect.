package com.jamesrios.crm.dto.response.pos;

import com.jamesrios.crm.entity.pos.*;

import java.math.BigDecimal;
import java.util.List;

public final class OperacionSalonDTO {
    private OperacionSalonDTO() {}

    public record CajaActual(Long id) {}

    public record ClientePos(long id, String nombre, String direccion) {}

    public record Clientes(List<ClientePos> items) {}

    public record Entrega(long pedidoId, Canal canal, Long mesaId, String direccionEntrega) {}

    public record Entregas(List<Entrega> items) {}

    public record EstadoPedido(long pedidoId, EstadoServicio estadoServicio) {}

    public record LineaCocina(
            long id,
            String nombre,
            BigDecimal cantidad,
            String nota,
            List<ModificadorVentaResponseDTO> modificadores) {
        static LineaCocina de(VentaDetalleResponseDTO d) {
            return new LineaCocina(d.id(), d.nombre(), d.cantidad(), d.nota(), d.modificadores());
        }
    }

    public record Comanda(
            long pedidoId,
            Canal canal,
            Long mesaId,
            EstadoServicio estadoServicio,
            List<LineaCocina> detalles) {
        public static Comanda de(ComandaResponseDTO c) {
            return new Comanda(
                    c.pedidoId(),
                    c.canal(),
                    c.mesaId(),
                    c.estadoServicio(),
                    c.detalles().stream().map(LineaCocina::de).toList());
        }
    }

    public record Comandas(List<Comanda> items) {}
}
