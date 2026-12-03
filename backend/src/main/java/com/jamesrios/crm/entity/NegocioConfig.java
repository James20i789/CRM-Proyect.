package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "NEGOCIO_CONFIG")
public class NegocioConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "NOMBRE_COMERCIAL", length = 120, nullable = false)
    private String nombreComercial;

    @Enumerated(EnumType.STRING)
    @Column(name = "RUBRO", length = 16, nullable = false)
    private Rubro rubro;

    @Column(name = "MONEDA", length = 3, nullable = false)
    private String moneda;

    @Column(name = "TASA_IMPUESTO", precision = 5, scale = 2, nullable = false)
    private BigDecimal tasaImpuesto;

    @Column(name = "PREFIJO_TICKET", length = 12, nullable = false)
    private String prefijoTicket;

    @Column(name = "ZONA_HORARIA", length = 64, nullable = false)
    private String zonaHoraria;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_MESAS", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean usaMesas;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_COMANDA", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean usaComanda;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_DELIVERY", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean usaDelivery;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "USA_PUNTOS", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean usaPuntos;

    public void configurarPerfil(String nombre, Rubro rubro, String moneda, BigDecimal tasa,
                                 String prefijo, String zona) {
        this.nombreComercial = nombre;
        this.rubro = rubro;
        this.moneda = moneda;
        this.tasaImpuesto = tasa;
        this.prefijoTicket = prefijo;
        this.zonaHoraria = zona;
    }

    public void configurarFunciones(boolean mesas, boolean comanda, boolean delivery, boolean puntos) {
        this.usaMesas = mesas;
        this.usaComanda = comanda;
        this.usaDelivery = delivery;
        this.usaPuntos = puntos;
    }

    public Long getId() { return id; }
    public String getNombreComercial() { return nombreComercial; }
    public Rubro getRubro() { return rubro; }
    public String getMoneda() { return moneda; }
    public BigDecimal getTasaImpuesto() { return tasaImpuesto; }
    public String getPrefijoTicket() { return prefijoTicket; }
    public String getZonaHoraria() { return zonaHoraria; }
    public boolean isUsaMesas() { return usaMesas; }
    public boolean isUsaComanda() { return usaComanda; }
    public boolean isUsaDelivery() { return usaDelivery; }
    public boolean isUsaPuntos() { return usaPuntos; }
}
