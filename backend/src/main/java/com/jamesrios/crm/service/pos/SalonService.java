package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.response.pos.OperacionSalonDTO.*;
import com.jamesrios.crm.entity.pos.*;
import com.jamesrios.crm.repository.ClienteRepository;
import com.jamesrios.crm.repository.pos.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class SalonService {
    private final CajaRepository cajas;
    private final ClienteRepository clientes;
    private final PedidoRepository pedidos;
    private final FidelizacionRepository fidelizacion;

    public SalonService(
            CajaRepository cajas, ClienteRepository clientes, PedidoRepository pedidos,
            FidelizacionRepository fidelizacion) {
        this.cajas = cajas;
        this.clientes = clientes;
        this.pedidos = pedidos;
        this.fidelizacion = fidelizacion;
    }

    public CajaActual cajaActual() {
        return new CajaActual(cajas.findByEstado("ABIERTA").map(Caja::getId).orElse(null));
    }

    public Clientes clientes(Long clienteId) {
        if (clienteId == null) return new Clientes(clientes.contactosPos(), null);
        var cliente = clientes.activo(clienteId, "cliente");
        var contacto = new ClientePos(cliente.getId(), cliente.getNombre(), cliente.getDireccion());
        return new Clientes(List.of(contacto), fidelizacion.puntos(clienteId));
    }

    public Entregas entregas() {
        return new Entregas(
                pedidos.paraEntregar(EstadoServicio.LISTO, EstadoServicio.PENDIENTE).stream()
                        .map(
                                p ->
                                        new Entrega(
                                                p.getId(),
                                                p.getCanal(),
                                                p.getMesaId(),
                                                p.getDireccionEntrega()))
                        .toList());
    }
}
