package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "COMBO_ITEM")
public class ComboItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMBO_ID", nullable = false)
    private Combo combo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PRODUCTO_ID", nullable = false)
    private Producto producto;

    @Column(name = "CANTIDAD", precision = 12, scale = 3, nullable = false)
    private BigDecimal cantidad;

    protected ComboItem() {
        // Constructor requerido por JPA para materializar la línea.
    }

    ComboItem(Combo combo, Producto producto, BigDecimal cantidad) {
        this.combo = combo;
        this.producto = producto;
        this.cantidad = cantidad;
    }

    void cambiarCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
    public Producto getProducto() { return producto; }
    public BigDecimal getCantidad() { return cantidad; }
}
