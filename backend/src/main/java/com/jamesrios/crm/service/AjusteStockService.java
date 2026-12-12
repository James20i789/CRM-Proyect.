package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.AjusteStockRequestDTO;
import com.jamesrios.crm.dto.request.consulta.PaginaRequestDTO;
import com.jamesrios.crm.dto.response.*;
import com.jamesrios.crm.entity.TipoAjuste;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.exception.RecursoAusenteException;
import com.jamesrios.crm.repository.AjusteStockRepository;
import com.jamesrios.crm.repository.ProductoRepository;
import com.jamesrios.crm.repository.pos.DetallePosRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AjusteStockService {
    private final ProductoRepository productos;
    private final DetallePosRepository reservas;
    private final AjusteStockRepository ajustes;

    public AjusteStockService(ProductoRepository productos, DetallePosRepository reservas,
            AjusteStockRepository ajustes) {
        this.productos = productos;
        this.reservas = reservas;
        this.ajustes = ajustes;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public InventarioResponseDTO consultar(long id, PaginaRequestDTO pagina) {
        var producto = productos.findById(id)
                .orElseThrow(() -> new RecursoAusenteException("producto", id));
        var reservado = reservas.reservado(id);
        var fisico = producto.getStockActual();
        return new InventarioResponseDTO(id, producto.getNombre(), producto.isActivo(),
                producto.isControlaStock(), fisico, reservado, fisico.subtract(reservado),
                ajustes.pagina(id, pagina));
    }

    // Participa en la misma transacción que guarda la clave y la respuesta del POS.
    @Transactional(propagation = Propagation.MANDATORY)
    public AjusteStockResponseDTO registrar(long id, AjusteStockRequestDTO datos, UsuarioResponseDTO cuenta) {
        var producto = productos.bloquearActivo(id, "producto");
        if (!producto.isControlaStock()) {
            throw new ConflictoNegocioException("STOCK_NO_CONTROLADO",
                    "Activa el control de stock antes de registrar ajustes.");
        }
        var anterior = producto.getStockActual();
        if (datos.tipo() == TipoAjuste.ENTRADA) {
            producto.reponerStock(datos.cantidad());
        } else {
            producto.descontarStock(datos.cantidad());
            if (producto.getStockActual().compareTo(reservas.reservado(id)) < 0) {
                throw new ConflictoNegocioException("STOCK_RESERVADO",
                        "La salida afectaría unidades reservadas para pedidos pendientes.");
            }
        }
        productos.flush();
        return ajustes.registrar(id, datos, anterior, producto.getStockActual(), cuenta);
    }
}
