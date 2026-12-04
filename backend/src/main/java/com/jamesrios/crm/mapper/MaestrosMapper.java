package com.jamesrios.crm.mapper;

import com.jamesrios.crm.dto.response.*;
import com.jamesrios.crm.entity.*;
import java.util.Comparator;
import org.springframework.stereotype.Component;

@Component
public class MaestrosMapper {
    public CategoriaResponseDTO respuesta(Categoria c) {
        return new CategoriaResponseDTO(c.getId(), c.getNombre(), c.isActivo());
    }

    public ModificadorResponseDTO respuesta(Modificador m) {
        return new ModificadorResponseDTO(m.getId(), m.getNombre(), m.isActivo());
    }

    public ClienteResponseDTO respuesta(Cliente c) {
        return new ClienteResponseDTO(c.getId(), c.getNombre(), c.getTelefono(), c.getDocumento(),
                c.getCumpleanos(), c.getDireccion(), c.getPreferencias(), c.isActivo());
    }

    public ProductoResponseDTO respuesta(Producto p) {
        return new ProductoResponseDTO(p.getId(), p.getNombre(), p.getCategoria().getId(),
                p.getCategoria().getNombre(), p.getPrecioFinal(), p.isControlaStock(), p.getStockActual(),
                p.getStockMinimo(), p.isStockBajo(), p.isActivo());
    }

    public ComboResponseDTO respuesta(Combo c) {
        var items = c.getItems().stream()
                .map(i -> new ComboItemResponseDTO(i.getProducto().getId(), i.getProducto().getNombre(),
                        i.getCantidad()))
                .sorted(Comparator.comparingLong(ComboItemResponseDTO::productoId)).toList();
        return new ComboResponseDTO(c.getId(), c.getNombre(), c.getPrecioFinal(), items, c.isActivo());
    }
}
