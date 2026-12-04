package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;

@Entity
@Table(name = "COMBO")
public class Combo extends MaestroActivo {
    @Column(name = "PRECIO_FINAL", precision = 10, scale = 2, nullable = false)
    private BigDecimal precioFinal;

    @OneToMany(mappedBy = "combo", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ComboItem> items = new ArrayList<>();

    public void reemplazarReceta(BigDecimal precio, Map<Producto, BigDecimal> receta) {
        precioFinal = precio;
        Map<Long, ComboItem> existentes = new HashMap<>();
        for (ComboItem item : items) {
            existentes.put(item.getProducto().getId(), item);
        }
        for (var entrada : receta.entrySet()) {
            Producto producto = entrada.getKey();
            ComboItem item = existentes.remove(producto.getId());
            if (item == null) {
                items.add(new ComboItem(this, producto, entrada.getValue()));
            } else {
                item.cambiarCantidad(entrada.getValue());
            }
        }
        items.removeAll(existentes.values());
    }

    public BigDecimal getPrecioFinal() { return precioFinal; }
    public List<ComboItem> getItems() { return Collections.unmodifiableList(items); }
}
