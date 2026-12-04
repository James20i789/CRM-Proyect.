package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "PRODUCTO")
public class Producto extends MaestroActivo {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CATEGORIA_ID", nullable = false)
    private Categoria categoria;

    @Column(name = "PRECIO_FINAL", precision = 10, scale = 2, nullable = false)
    private BigDecimal precioFinal;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "CONTROLA_STOCK", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean controlaStock;

    @Column(name = "STOCK_ACTUAL", precision = 12, scale = 3, nullable = false)
    private BigDecimal stockActual;

    @Column(name = "STOCK_MINIMO", precision = 12, scale = 3, nullable = false)
    private BigDecimal stockMinimo;

    public void configurar(Categoria categoria, BigDecimal precioFinal, boolean controlaStock,
                           BigDecimal stockActual, BigDecimal stockMinimo) {
        this.categoria = categoria;
        this.precioFinal = precioFinal;
        this.controlaStock = controlaStock;
        this.stockActual = stockActual;
        this.stockMinimo = stockMinimo;
    }

    public Categoria getCategoria() { return categoria; }
    public BigDecimal getPrecioFinal() { return precioFinal; }
    public boolean isControlaStock() { return controlaStock; }
    public BigDecimal getStockActual() { return stockActual; }
    public BigDecimal getStockMinimo() { return stockMinimo; }
    public boolean isStockBajo() { return controlaStock && stockActual.compareTo(stockMinimo) <= 0; }
}
