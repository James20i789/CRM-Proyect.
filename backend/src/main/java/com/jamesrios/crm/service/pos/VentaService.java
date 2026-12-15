package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.entity.*;
import com.jamesrios.crm.entity.pos.*;
import com.jamesrios.crm.exception.*;
import com.jamesrios.crm.repository.*;
import com.jamesrios.crm.repository.pos.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@Transactional
public class VentaService {
    private final CajaService cajas;
    private final PedidoRepository pedidos;
    private final VentaRepository ventas;
    private final ClienteRepository clientes;
    private final ReglaCrmRepository reglas;
    private final CajaLibroRepository libro;
    private final DetallePosRepository detalles;
    private final InventarioPosService inventario;
    private final CobroService cobros;
    private final ConsultaVentaService consulta;

    public VentaService(
            CajaService cajas,
            PedidoRepository pedidos,
            VentaRepository ventas,
            ClienteRepository clientes,
            ReglaCrmRepository reglas,
            CajaLibroRepository libro,
            DetallePosRepository detalles,
            InventarioPosService inventario,
            CobroService cobros,
            ConsultaVentaService consulta) {
        this.cajas = cajas;
        this.pedidos = pedidos;
        this.ventas = ventas;
        this.clientes = clientes;
        this.reglas = reglas;
        this.libro = libro;
        this.detalles = detalles;
        this.inventario = inventario;
        this.cobros = cobros;
        this.consulta = consulta;
    }

    public VentaResponseDTO registrar(VentaRequestDTO dto) {
        var h = dto.cabecera();
        long caja = h.cajaId() == null ? cajas.actual().getId() : h.cajaId();
        cajas.bloquearAbierta(caja);
        var regla = reglas.buscarPerfil(1).orElseThrow(ConfiguracionAusenteException::new);
        var config = regla.getNegocio();
        comprobarCondiciones(dto, regla);
        Cliente cliente =
                h.clienteId() == null ? null : clientes.bloquearActivo(h.clienteId(), "cliente");
        String direccion = validarCanal(h, config, cliente);
        long canje = h.puntosCanje() == null ? 0 : h.puntosCanje();
        if (canje > 0 && (!config.isUsaPuntos() || cliente == null)) {
            throw new ConflictoNegocioException(
                    "CANJE_NO_DISPONIBLE", "El canje requiere un cliente y el programa activo.");
        }
        if (h.modalidad() == Modalidad.AL_ENTREGAR && !dto.pagos().isEmpty()) {
            throw new ConflictoNegocioException(
                    "PAGO_ANTICIPADO", "En esta modalidad los pagos se registran al entregar.");
        }
        if (canje > 0) cobros.validarCanje(h.clienteId(), canje);
        var pedido =
                pedidos.saveAndFlush(
                        new Pedido(
                                caja,
                                h.clienteId(),
                                h.mesaId(),
                                h.canal(),
                                h.modalidad(),
                                direccion,
                                h.descuento() == null ? BigDecimal.ZERO : h.descuento(),
                                canje,
                                regla));
        inventario.reservar(pedido.getId(), dto.detalles());
        var importes = calcularImportes(pedido);
        if (dto.condiciones() != null && importes.total().compareTo(dto.condiciones().total()) != 0) {
            throw new ConflictoNegocioException(
                    "TOTAL_MODIFICADO", "El total calculado difiere del ticket. Revisa los importes.");
        }
        if (h.modalidad() == Modalidad.INMEDIATO) {
            cobros.cobrar(pedido, dto.pagos(), importes);
        }
        return consulta.respuesta(pedido);
    }

    private ImportesVenta calcularImportes(Pedido pedido) {
        var bruto = detalles.bruto(pedido.getId());
        CajaService.comprobarImporte(bruto);
        return ImportesVenta.calcular(pedido, bruto);
    }

    private void comprobarCondiciones(VentaRequestDTO dto, ReglaCrm regla) {
        var esperado = dto.condiciones();
        if (esperado == null) return;
        var negocio = regla.getNegocio();
        boolean cambioPuntos = dto.cabecera().clienteId() != null
                && (esperado.usaPuntos() != negocio.isUsaPuntos()
                    || (negocio.isUsaPuntos()
                        && (esperado.valorPunto().compareTo(regla.getValorPunto()) != 0
                            || esperado.gastoPorPunto().compareTo(regla.getGastoPorPunto()) != 0)));
        if (!esperado.moneda().equals(negocio.getMoneda())
                || esperado.tasaImpuesto().compareTo(negocio.getTasaImpuesto()) != 0 || cambioPuntos) {
            throw new ConflictoNegocioException(
                    "CONDICIONES_MODIFICADAS",
                    "Cambió la configuración del negocio. Revisa el impuesto, la moneda y los puntos.");
        }
    }

    private String validarCanal(VentaCabeceraRequestDTO h, NegocioConfig config, Cliente cliente) {
        if (h.canal() == Canal.MESA) {
            if (!config.isUsaMesas() || h.mesaId() == null) {
                throw new ConflictoNegocioException(
                        "MESA_NO_DISPONIBLE", "Este canal requiere mesas habilitadas y una mesa.");
            }
            if (!libro.bloquearMesa(h.mesaId())) {
                throw new RecursoAusenteException("mesa", h.mesaId());
            }
        } else if (h.mesaId() != null) {
            throw new ConflictoNegocioException(
                    "MESA_INCOMPATIBLE", "La mesa pertenece al canal MESA.");
        }
        if (h.canal() != Canal.DELIVERY) {
            return null;
        }
        if (!config.isUsaDelivery()) {
            throw new ConflictoNegocioException(
                    "DELIVERY_DESHABILITADO", "El delivery está deshabilitado.");
        }
        String direccion = h.direccionEntrega();
        if ((direccion == null || direccion.isBlank()) && cliente != null) {
            direccion = cliente.getDireccion();
        }
        if (direccion == null || direccion.isBlank()) {
            throw new ConflictoNegocioException(
                    "FALTA_DIRECCION", "Indique la dirección de entrega.");
        }
        return direccion.strip();
    }

    public VentaResponseDTO cobrar(long id, VentaCobroRequestDTO dto) {
        var p = bloquearParaLiquidacion(id);
        if (p.getEstadoServicio() != EstadoServicio.ENTREGADO
                || ventas.findByPedidoId(id).isPresent()) {
            throw new ConflictoNegocioException(
                    "COBRO_NO_PERMITIDO", "Se requiere un pedido entregado y pendiente de cobro.");
        }
        cobros.cobrar(p, dto.pagos(), calcularImportes(p));
        return consulta.respuesta(p);
    }

    public VentaResponseDTO avanzar(long id, VentaEstadoRequestDTO dto) {
        var p = pedido(id);
        p.avanzar(dto.estado());
        return consulta.respuesta(p);
    }

    public VentaResponseDTO anular(long id, VentaAnulacionRequestDTO dto) {
        var p = bloquearParaLiquidacion(id);
        var venta = ventas.findByPedidoId(id);
        boolean anulado = p.getEstadoServicio() == EstadoServicio.ANULADO;
        String cobro = anulado ? "ANULADO" : venta.map(Venta::getEstado).orElse("PENDIENTE");
        if (dto.estadoCobroEsperado() != null
                && (!cobro.equals(dto.estadoCobroEsperado())
                        || !p.getEstadoServicio().name().equals(dto.estadoServicioEsperado()))) {
            throw new ConflictoNegocioException(
                    "ESTADO_PEDIDO_MODIFICADO",
                    "El estado del pedido cambió. Revisa el comprobante antes de confirmar la anulación.");
        }
        if (anulado) {
            throw new ConflictoNegocioException("YA_ANULADO", "La operación ya está anulada.");
        }
        String motivo = dto.motivo().strip();
        if (venta.isPresent()) {
            cobros.anularVenta(venta.get(), motivo);
        } else {
            detalles.liberar(id);
        }
        p.anular(motivo);
        return consulta.respuesta(p);
    }

    // Cobro y anulación bloquean primero el pedido, incluso si aún no existe una venta.
    private Pedido bloquearParaLiquidacion(long id) {
        var p = pedidos.bloquear(id).orElseThrow(() -> new RecursoAusenteException("pedido", id));
        cajas.bloquearAbierta(p.getCajaId());
        if (p.getClienteId() != null) {
            clientes.bloquear(p.getClienteId())
                    .orElseThrow(() -> new RecursoAusenteException("cliente", p.getClienteId()));
        }
        return p;
    }

    private Pedido pedido(long id) {
        return pedidos.findById(id).orElseThrow(() -> new RecursoAusenteException("pedido", id));
    }
}
