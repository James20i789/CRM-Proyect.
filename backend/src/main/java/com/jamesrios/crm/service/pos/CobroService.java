package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.request.pos.VentaPagoRequestDTO;
import com.jamesrios.crm.entity.pos.*;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.repository.pos.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CobroService {
    private final VentaRepository ventas;
    private final DetallePosRepository detalles;
    private final CajaLibroRepository caja;
    private final FidelizacionRepository crm;
    private final InventarioPosService inventario;

    public CobroService(
            VentaRepository ventas,
            DetallePosRepository detalles,
            CajaLibroRepository caja,
            FidelizacionRepository crm,
            InventarioPosService inventario) {
        this.ventas = ventas;
        this.detalles = detalles;
        this.caja = caja;
        this.crm = crm;
        this.inventario = inventario;
    }

    public void validarCanje(long clienteId, long canje) {
        if (canje > crm.puntos(clienteId).saldoDisponible()) {
            throw new ConflictoNegocioException(
                    "PUNTOS_INSUFICIENTES", "El canje supera los puntos disponibles del cliente.");
        }
    }

    public void cobrar(Pedido p, List<VentaPagoRequestDTO> pagos, ImportesVenta importes) {
        // El pedido al entregar ya está incluido en el reservado. No descontarlo dos veces.
        if (p.getModalidad() == Modalidad.AL_ENTREGAR && p.getPuntosCanje() > 0
                && crm.puntos(p.getClienteId()).saldoDisponible() < 0) {
            throw new ConflictoNegocioException(
                    "RESERVA_SIN_SALDO", "El saldo ya no cubre los puntos reservados. Revisa los pedidos del cliente.");
        }
        if (pagos.isEmpty() && importes.total().signum() != 0) {
            throw new ConflictoNegocioException(
                    "PAGO_INSUFICIENTE", "Faltan los pagos del ticket.");
        }
        if (importes.total().signum() == 0 && !pagos.isEmpty()) {
            throw new ConflictoNegocioException(
                    "TICKET_SIN_SALDO", "El ticket está cubierto. Envíe la lista de pagos vacía.");
        }
        var venta = ventas.saveAndFlush(new Venta(p, importes));
        detalles.congelarVenta(p.getId(), venta.getId());
        inventario.consumir(p.getId());
        aplicarPagos(venta, pagos);
        long ganados =
                p.isUsaPuntos() && p.getClienteId() != null
                        ? importes.subtotal()
                                .divideToIntegralValue(p.getGastoPorPunto())
                                .longValueExact()
                        : 0L;
        crm.registrar(venta, ganados, p.getPuntosCanje());
    }

    private void aplicarPagos(Venta venta, List<VentaPagoRequestDTO> pagos) {
        var electronico =
                pagos.stream()
                        .filter(p -> p.metodo() != MetodoPago.EFECTIVO)
                        .map(VentaPagoRequestDTO::recibido)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendiente = venta.getTotal().subtract(electronico);
        if (pendiente.signum() < 0) {
            throw new ConflictoNegocioException(
                    "EXCESO_NO_EFECTIVO", "Los medios electrónicos superan el total.");
        }
        for (var pago : pagos) {
            BigDecimal aplicado = pago.recibido();
            if (pago.metodo() == MetodoPago.EFECTIVO) {
                aplicado = pendiente.min(pago.recibido());
                pendiente = pendiente.subtract(aplicado);
            }
            caja.pago(venta, pago.metodo(), pago.recibido(), aplicado);
        }
        if (pendiente.signum() != 0) {
            throw new ConflictoNegocioException(
                    "PAGO_INSUFICIENTE", "Los pagos no cubren el total.");
        }
    }

    public void anularVenta(Venta v, String motivo) {
        long neto = v.getClienteId() == null ? 0 : crm.puntosNetos(v.getId());
        if (neto > 0) {
            var puntos = crm.puntos(v.getClienteId());
            if (puntos.saldoReservado() > 0 && puntos.saldoDisponible() < neto) {
                throw new ConflictoNegocioException(
                        "PUNTOS_RESERVADOS", "La anulación dejaría sin respaldo el canje de un pedido pendiente.");
            }
        }
        v.anular(motivo);
        ventas.flush();
        inventario.reponer(v.getId());
        caja.revertir(v.getId(), motivo);
        crm.revertir(v, neto);
    }
}
