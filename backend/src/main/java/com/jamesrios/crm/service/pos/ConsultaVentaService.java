package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.entity.pos.*;
import com.jamesrios.crm.exception.RecursoAusenteException;
import com.jamesrios.crm.repository.pos.*;
import com.jamesrios.crm.service.NegocioConfigService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
public class ConsultaVentaService {
    private final PedidoRepository pedidos;
    private final VentaRepository ventas;
    private final CajaLibroRepository libro;
    private final DetallePosRepository detalles;

    private final NegocioConfigService config;

    public ConsultaVentaService(
            PedidoRepository pedidos,
            VentaRepository ventas,
            CajaLibroRepository libro,
            DetallePosRepository detalles,
            NegocioConfigService config) {
        this.config = config;
        this.pedidos = pedidos;
        this.ventas = ventas;
        this.libro = libro;
        this.detalles = detalles;
    }

    public VentaResponseDTO consultar(long id) {
        return respuesta(
                pedidos.findById(id).orElseThrow(() -> new RecursoAusenteException("pedido", id)));
    }

    public ListaVentaResponseDTO listar() {
        return new ListaVentaResponseDTO(
                pedidos.findAllByOrderByIdDesc().stream().map(this::respuesta).toList());
    }

    public ListaMesaResponseDTO mesas() {
        return new ListaMesaResponseDTO(config.consultar().usaMesas() ? libro.mesas() : List.of());
    }

    public ListaComandaResponseDTO comandas() {
        var abiertos =
                List.of(
                        EstadoServicio.PENDIENTE,
                        EstadoServicio.EN_PREPARACION,
                        EstadoServicio.LISTO);
        return new ListaComandaResponseDTO(
                pedidos.comandas(abiertos).stream()
                        .map(
                                p ->
                                        new ComandaResponseDTO(
                                                p.getId(),
                                                p.getMesaId(),
                                                p.getCanal(),
                                                p.getEstadoServicio(),
                                                p.getFechaApertura(),
                                                detalles.detalles(p.getId())))
                        .toList());
    }

    public VentaResponseDTO respuesta(Pedido p) {
        Venta v = ventas.findByPedidoId(p.getId()).orElse(null);
        var importes =
                v == null
                        ? ImportesVenta.calcular(p, detalles.bruto(p.getId()))
                        : new ImportesVenta(
                                v.getBruto(),
                                v.getDescuento(),
                                v.getSubtotal(),
                                v.getImpuesto(),
                                v.getTotal());
        List<VentaPagoResponseDTO> pagos = v == null ? List.of() : libro.pagos(v.getId());
        boolean anulado = p.getEstadoServicio() == EstadoServicio.ANULADO;
        String cobro = anulado ? "ANULADO" : v == null ? "PENDIENTE" : v.getEstado();
        String estado = v == null ? p.getEstadoServicio().name() : cobro;
        return new VentaResponseDTO(
                p.getId(),
                p.getCajaId(),
                p.getClienteId(),
                p.getCanal(),
                p.getModalidad(),
                p.getMesaId(),
                p.getDireccionEntrega(),
                estado,
                p.getEstadoServicio(),
                cobro,
                p.getFechaApertura(),
                v == null ? null : v.getFechaCobro(),
                v == null ? null : v.getTicket(),
                p.getMoneda(),
                p.getTasaImpuesto(),
                importes.bruto(),
                importes.descuento(),
                importes.subtotal(),
                importes.impuesto(),
                importes.total(),
                pagos.stream()
                        .map(VentaPagoResponseDTO::vuelto)
                        .reduce(BigDecimal.ZERO, BigDecimal::add),
                p.getMotivoAnulacion(),
                v == null ? detalles.detalles(p.getId()) : detalles.detallesFacturados(v.getId()),
                pagos);
    }
}
