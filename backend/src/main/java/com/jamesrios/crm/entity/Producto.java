package com.jamesrios.crm.entity;

import com.jamesrios.crm.exception.ConflictoNegocioException;

import jakarta.persistence.*;

import org.hibernate.type.NumericBooleanConverter;

import java.math.BigDecimal;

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

    protected Producto() {
        // Constructor para JPA.
    }

    public Producto(BigDecimal stockInicial) {
        this.stockActual = stockInicial;
    }

    public void configurar(Categoria categoria, BigDecimal precioFinal, boolean controlaStock,
                           BigDecimal stockMinimo) {
        this.categoria = categoria;
        this.precioFinal = precioFinal;
        this.controlaStock = controlaStock;
        this.stockMinimo = stockMinimo;
    }

    public void descontarStock(BigDecimal cantidad) {
        if (stockActual.compareTo(cantidad) < 0) {
            throw new ConflictoNegocioException("STOCK_INSUFICIENTE", "Stock físico insuficiente.");
        }
        stockActual = stockActual.subtract(cantidad);
    }

    public void reponerStock(BigDecimal cantidad) {
        var nuevoStock = stockActual.add(cantidad);
        if (nuevoStock.compareTo(new BigDecimal("999999999.999")) > 0) {
            throw new ConflictoNegocioException("STOCK_FUERA_DE_RANGO", "La reposición supera la capacidad de stock.");
        }
        stockActual = nuevoStock;
    }

    public Categoria getCategoria() { return categoria; }
    public BigDecimal getPrecioFinal() { return precioFinal; }
    public boolean isControlaStock() { return controlaStock; }
    public BigDecimal getStockActual() { return stockActual; }
    public BigDecimal getStockMinimo() { return stockMinimo; }
    public boolean isStockBajo() { return controlaStock && stockActual.compareTo(stockMinimo) <= 0; }
}
