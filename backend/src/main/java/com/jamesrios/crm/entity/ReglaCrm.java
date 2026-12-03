package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "REGLA_CRM")
public class ReglaCrm {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "NEGOCIO_ID", nullable = false, unique = true)
    private NegocioConfig negocio;

    @Column(name = "GASTO_POR_PUNTO", precision = 10, scale = 2)
    private BigDecimal gastoPorPunto;

    @Column(name = "VALOR_PUNTO", precision = 10, scale = 2)
    private BigDecimal valorPunto;

    public void configurarPuntos(BigDecimal gastoPorPunto, BigDecimal valorPunto) {
        this.gastoPorPunto = gastoPorPunto;
        this.valorPunto = valorPunto;
    }

    public NegocioConfig getNegocio() { return negocio; }
    public BigDecimal getGastoPorPunto() { return gastoPorPunto; }
    public BigDecimal getValorPunto() { return valorPunto; }
}
