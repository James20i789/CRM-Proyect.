package com.jamesrios.crm.entity.pos;

import jakarta.persistence.*;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "VENTA")
public class Venta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "PEDIDO_ID", precision = 12)
    private Long pedidoId;

    @Column(name = "CAJA_ID", precision = 12)
    private Long cajaId;

    @Column(name = "CLIENTE_ID", precision = 12)
    private Long clienteId;

    @Column(name = "TICKET", length = 40)
    private String ticket;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "FECHA_COBRO")
    private Instant fechaCobro;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "FECHA_ANULACION")
    private Instant fechaAnulacion;

    @Column(name = "MOTIVO_ANULACION", length = 250)
    private String motivoAnulacion;

    @Column(name = "ESTADO", length = 8)
    private String estado;

    @Column(name = "RUBRO", length = 16)
    private String rubro;

    @Column(name = "MONEDA", length = 3)
    private String moneda;

    @Column(name = "TASA_IMPUESTO", precision = 5, scale = 2)
    private BigDecimal tasaImpuesto;

    @Column(name = "BRUTO", precision = 10, scale = 2)
    private BigDecimal bruto;

    @Column(name = "DESCUENTO", precision = 10, scale = 2)
    private BigDecimal descuento;

    @Column(name = "SUBTOTAL", precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "IMPUESTO", precision = 10, scale = 2)
    private BigDecimal impuesto;

    @Column(name = "TOTAL", precision = 10, scale = 2)
    private BigDecimal total;

    protected Venta() {
        // JPA materializa la entidad desde Oracle.
    }

    public Venta(Pedido pedido, ImportesVenta importes) {
        pedidoId = pedido.getId();
        cajaId = pedido.getCajaId();
        clienteId = pedido.getClienteId();
        ticket = pedido.getPrefijoTicket() + "-" + pedidoId;
        fechaCobro = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        estado = "PAGADO";
        rubro = pedido.getRubro();
        moneda = pedido.getMoneda();
        tasaImpuesto = pedido.getTasaImpuesto();
        bruto = importes.bruto();
        descuento = importes.descuento();
        subtotal = importes.subtotal();
        impuesto = importes.impuesto();
        total = importes.total();
    }

    public void anular(String motivo) {
        estado = "ANULADO";
        motivoAnulacion = motivo;
        fechaAnulacion = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public Long getPedidoId() {
        return pedidoId;
    }

    public Long getCajaId() {
        return cajaId;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public String getTicket() {
        return ticket;
    }

    public Instant getFechaCobro() {
        return fechaCobro;
    }

    public Instant getFechaAnulacion() {
        return fechaAnulacion;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    public String getEstado() {
        return estado;
    }

    public String getRubro() {
        return rubro;
    }

    public String getMoneda() {
        return moneda;
    }

    public BigDecimal getTasaImpuesto() {
        return tasaImpuesto;
    }

    public BigDecimal getBruto() {
        return bruto;
    }

    public BigDecimal getDescuento() {
        return descuento;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getImpuesto() {
        return impuesto;
    }

    public BigDecimal getTotal() {
        return total;
    }
}
