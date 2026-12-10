package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.response.pos.OperacionSalonDTO.*;
import com.jamesrios.crm.entity.pos.*;
import com.jamesrios.crm.repository.ClienteRepository;
import com.jamesrios.crm.repository.pos.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SalonService {
    private final CajaRepository cajas;
    private final ClienteRepository clientes;
    private final PedidoRepository pedidos;

    public SalonService(
            CajaRepository cajas, ClienteRepository clientes, PedidoRepository pedidos) {
        this.cajas = cajas;
        this.clientes = clientes;
        this.pedidos = pedidos;
    }

    public CajaActual cajaActual() {
        return new CajaActual(cajas.findByEstado("ABIERTA").map(Caja::getId).orElse(null));
    }

    public Clientes clientes() {
        return new Clientes(clientes.contactosPos());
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
