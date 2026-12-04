package com.jamesrios.crm.entity.pos;

import com.jamesrios.crm.entity.ReglaCrm;
import com.jamesrios.crm.exception.ConflictoNegocioException;

import jakarta.persistence.*;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.NumericBooleanConverter;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "PEDIDO")
public class Pedido {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "CAJA_ID", precision = 12)
    private Long cajaId;

    @Column(name = "CLIENTE_ID", precision = 12)
    private Long clienteId;

    @Column(name = "MESA_ID", precision = 12)
    private Long mesaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "CANAL", length = 20)
    private Canal canal;

    @Enumerated(EnumType.STRING)
    @Column(name = "MODALIDAD", length = 20)
    private Modalidad modalidad;

    @Enumerated(EnumType.STRING)
    @Column(name = "ESTADO_SERVICIO", length = 20)
    private EstadoServicio estadoServicio;

    @Column(name = "DIRECCION_ENTREGA", length = 250)
    private String direccionEntrega;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "FECHA_APERTURA")
    private Instant fechaApertura;

    @Column(name = "MONEDA", length = 3)
    private String moneda;

    @Column(name = "RUBRO", length = 16)
    private String rubro;

    @Column(name = "PREFIJO_TICKET", length = 12)
    private String prefijoTicket;

    @Column(name = "TASA_IMPUESTO", precision = 5, scale = 2)
    private BigDecimal tasaImpuesto;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_COMANDA", columnDefinition = "NUMBER(1)")
    private boolean usaComanda;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_PUNTOS", columnDefinition = "NUMBER(1)")
    private boolean usaPuntos;

    @Column(name = "GASTO_POR_PUNTO", precision = 10, scale = 2)
    private BigDecimal gastoPorPunto;

    @Column(name = "VALOR_PUNTO", precision = 10, scale = 2)
    private BigDecimal valorPunto;

    @Column(name = "DESCUENTO_MANUAL", precision = 10, scale = 2)
    private BigDecimal descuentoManual;

    @Column(name = "PUNTOS_CANJE", precision = 12)
    private long puntosCanje;

    @Column(name = "MOTIVO_ANULACION", length = 250)
    private String motivoAnulacion;

    protected Pedido() {
        // JPA materializa la entidad desde Oracle.
    }

    public Pedido(
            long cajaId,
            Long clienteId,
            Long mesaId,
            Canal canal,
            Modalidad modalidad,
            String direccion,
            BigDecimal descuento,
            long canje,
            ReglaCrm reglas) {
        var negocio = reglas.getNegocio();
        this.cajaId = cajaId;
        this.clienteId = clienteId;
        this.mesaId = mesaId;
        this.canal = canal;
        this.modalidad = modalidad;
        this.direccionEntrega = direccion;
        this.descuentoManual = descuento;
        this.puntosCanje = canje;
        this.fechaApertura = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        this.moneda = negocio.getMoneda();
        this.rubro = negocio.getRubro().name();
        this.prefijoTicket = negocio.getPrefijoTicket();
        this.tasaImpuesto = negocio.getTasaImpuesto();
        this.usaComanda = negocio.isUsaComanda();
        this.usaPuntos = negocio.isUsaPuntos();
        this.gastoPorPunto = reglas.getGastoPorPunto();
        this.valorPunto = reglas.getValorPunto();
        this.estadoServicio =
                modalidad == Modalidad.INMEDIATO && canal == Canal.MOSTRADOR && !usaComanda
                        ? EstadoServicio.ENTREGADO
                        : EstadoServicio.PENDIENTE;
    }

    public void avanzar(EstadoServicio nuevo) {
        boolean valido =
                switch (estadoServicio) {
                    case PENDIENTE ->
                            nuevo
                                    == (usaComanda
                                            ? EstadoServicio.EN_PREPARACION
                                            : EstadoServicio.ENTREGADO);
                    case EN_PREPARACION -> nuevo == EstadoServicio.LISTO;
                    case LISTO -> nuevo == EstadoServicio.ENTREGADO;
                    default -> false;
                };
        if (!valido) {
            throw new ConflictoNegocioException(
                    "TRANSICION_INVALIDA", "El pedido no admite ese cambio de estado.");
        }
        estadoServicio = nuevo;
    }

    public void anular(String motivo) {
        estadoServicio = EstadoServicio.ANULADO;
        motivoAnulacion = motivo;
    }

    public Long getId() {
        return id;
    }

    public Long getCajaId() {
        return cajaId;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public Long getMesaId() {
        return mesaId;
    }

    public Canal getCanal() {
        return canal;
    }

    public Modalidad getModalidad() {
        return modalidad;
    }

    public EstadoServicio getEstadoServicio() {
        return estadoServicio;
    }

    public String getDireccionEntrega() {
        return direccionEntrega;
    }

    public Instant getFechaApertura() {
        return fechaApertura;
    }

    public String getMoneda() {
        return moneda;
    }

    public String getRubro() {
        return rubro;
    }

    public String getPrefijoTicket() {
        return prefijoTicket;
    }

    public BigDecimal getTasaImpuesto() {
        return tasaImpuesto;
    }

    public boolean isUsaComanda() {
        return usaComanda;
    }

    public boolean isUsaPuntos() {
        return usaPuntos;
    }

    public BigDecimal getGastoPorPunto() {
        return gastoPorPunto;
    }

    public BigDecimal getValorPunto() {
        return valorPunto;
    }

    public BigDecimal getDescuentoManual() {
        return descuentoManual;
    }

    public long getPuntosCanje() {
        return puntosCanje;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }
}
