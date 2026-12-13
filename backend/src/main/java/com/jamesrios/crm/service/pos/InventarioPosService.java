package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.request.pos.VentaDetalleRequestDTO;
import com.jamesrios.crm.entity.*;
import com.jamesrios.crm.exception.*;
import com.jamesrios.crm.repository.*;
import com.jamesrios.crm.repository.pos.DetallePosRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.util.*;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class InventarioPosService {
    private final ProductoRepository productos;
    private final ComboRepository combos;
    private final ModificadorRepository modificadores;
    private final DetallePosRepository detalles;

    public InventarioPosService(
            ProductoRepository productos,
            ComboRepository combos,
            ModificadorRepository modificadores,
            DetallePosRepository detalles) {
        this.productos = productos;
        this.combos = combos;
        this.modificadores = modificadores;
        this.detalles = detalles;
    }

    public void reservar(long pedido, List<VentaDetalleRequestDTO> lineas) {
        var idsCombos = new TreeSet<Long>();
        var idsProductos = new TreeSet<Long>();
        for (var linea : lineas) {
            if (linea.comboId() != null) {
                idsCombos.add(linea.comboId());
            } else {
                idsProductos.add(linea.productoId());
            }
        }
        Map<Long, Combo> recetas = new HashMap<>();
        for (long id : idsCombos) {
            Combo combo = combos.bloquearActivo(id, "combo");
            recetas.put(id, combo);
            combo.getItems().forEach(i -> idsProductos.add(i.getProducto().getId()));
        }
        Map<Long, Producto> catalogo = new HashMap<>();
        for (long id : idsProductos) {
            catalogo.put(id, productos.bloquearActivo(id, "producto"));
        }
        for (var linea : lineas) {
            if (linea.comboId() == null) {
                var p = catalogo.get(linea.productoId());
                long id = guardarLinea(pedido, linea, p.getNombre(), p.getPrecioFinal());
                reservarProducto(id, p, linea.cantidad());
            } else {
                var combo = recetas.get(linea.comboId());
                comprobarReceta(linea, combo);
                long id = guardarLinea(pedido, linea, combo.getNombre(), combo.getPrecioFinal());
                for (var item : combo.getItems()) {
                    reservarProducto(
                            id,
                            catalogo.get(item.getProducto().getId()),
                            item.getCantidad().multiply(linea.cantidad()));
                }
            }
        }
    }

    private void comprobarReceta(VentaDetalleRequestDTO linea, Combo combo) {
        if (linea.referencia() == null) return;
        var esperada = new HashMap<Long, BigDecimal>();
        for (var item : linea.referencia().receta()) {
            esperada.put(item.productoId(), item.cantidad());
        }
        if (esperada.size() != combo.getItems().size()) throw articuloModificado();
        for (var item : combo.getItems()) {
            var cantidad = esperada.get(item.getProducto().getId());
            if (cantidad == null || cantidad.compareTo(item.getCantidad()) != 0) {
                throw articuloModificado();
            }
        }
    }

    private ConflictoNegocioException articuloModificado() {
        return new ConflictoNegocioException(
                "ARTICULO_MODIFICADO", "Cambió un artículo del ticket. Revisa el catálogo antes de continuar.");
    }

    private long guardarLinea(
            long pedido, VentaDetalleRequestDTO linea, String nombre, BigDecimal precio) {
        var referencia = linea.referencia();
        if (referencia != null && (!nombre.equals(referencia.nombre())
                || precio.compareTo(referencia.precioUnitario()) != 0)) {
            throw articuloModificado();
        }
        var importe = precio.multiply(linea.cantidad()).setScale(2, RoundingMode.HALF_UP);
        CajaService.comprobarImporte(importe);
        long id =
                detalles.linea(
                        pedido,
                        linea.productoId(),
                        linea.comboId(),
                        nombre,
                        linea.cantidad(),
                        precio,
                        importe,
                        linea.nota());
        guardarModificadores(id, linea);
        return id;
    }

    private void guardarModificadores(long detalle, VentaDetalleRequestDTO linea) {
        if (linea.modificadores() == null || linea.modificadores().isEmpty()) return;
        var esperados = new HashMap<Long, String>();
        if (linea.referencia() != null && linea.referencia().modificadores() != null) {
            for (var seleccionado : linea.referencia().modificadores()) {
                esperados.put(seleccionado.id(), seleccionado.nombre());
            }
        }
        for (long id : linea.modificadores()) {
            var mod = modificadores.bloquear(id).filter(Modificador::isActivo);
            if (!esperados.isEmpty() && (mod.isEmpty() || !mod.get().getNombre().equals(esperados.get(id)))) {
                throw new ConflictoNegocioException(
                        "MODIFICADOR_MODIFICADO",
                        "Cambió una indicación del ticket. Revisa los modificadores antes de continuar.");
            }
            var activo = mod.orElseThrow(() -> new RecursoAusenteException("modificador", id));
            detalles.modificador(detalle, id, activo.getNombre());
        }
    }

    private void reservarProducto(long detalle, Producto producto, BigDecimal unidades) {
        if (unidades.stripTrailingZeros().scale() > 3
                || unidades.compareTo(new BigDecimal("999999999.999")) > 0) {
            throw new ConflictoNegocioException(
                    "CANTIDAD_FUERA_DE_RANGO", "La receta requiere una cantidad no representable.");
        }
        var reserva = producto.isControlaStock() ? unidades : BigDecimal.ZERO;
        if (producto.isControlaStock()
                && producto.getStockActual()
                                .subtract(detalles.reservado(producto.getId()))
                                .compareTo(reserva)
                        < 0) {
            throw new ConflictoNegocioException(
                    "STOCK_INSUFICIENTE", "Stock insuficiente para " + producto.getNombre() + ".");
        }
        detalles.componente(detalle, producto.getId(), unidades, reserva);
    }

    public void consumir(long pedido) {
        for (var r : detalles.reservas(pedido)) {
            var p = productos.bloquearActivo(r.productoId(), "producto");
            p.descontarStock(r.cantidad());
        }
        detalles.liberar(pedido);
    }

    public void reponer(long venta) {
        for (var r : detalles.descontadas(venta)) {
            var p = productos.bloquear(r.productoId()).orElseThrow();
            p.reponerStock(r.cantidad());
        }
    }
}
