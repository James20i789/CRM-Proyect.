package com.jamesrios.crm.entity.pos;

import com.jamesrios.crm.exception.ConflictoNegocioException;

import jakarta.persistence.*;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "CAJA")
public class Caja {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "ESTADO", length = 8)
    private String estado;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "APERTURA")
    private Instant apertura;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "CIERRE")
    private Instant cierre;

    @Column(name = "MONTO_INICIAL", precision = 10, scale = 2)
    private BigDecimal montoInicial;

    @Column(name = "ESPERADO", precision = 10, scale = 2)
    private BigDecimal esperado;

    @Column(name = "CONTADO", precision = 10, scale = 2)
    private BigDecimal contado;

    @Column(name = "DIFERENCIA", precision = 10, scale = 2)
    private BigDecimal diferencia;

    @Column(name = "MONEDA", length = 3, nullable = false)
    private String moneda;

    protected Caja() {
        // JPA materializa la entidad desde Oracle.
    }

    public Caja(BigDecimal inicial, String moneda) {
        this.moneda = moneda;
        this.estado = "ABIERTA";
        this.apertura = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        this.montoInicial = inicial;
    }

    public void exigirAbierta() {
        if (!"ABIERTA".equals(estado)) {
            throw new ConflictoNegocioException("CAJA_CERRADA", "La caja original está cerrada.");
        }
    }

    public void cerrar(BigDecimal esperado, BigDecimal contado) {
        exigirAbierta();
        this.esperado = esperado;
        this.contado = contado;
        this.diferencia = contado.subtract(esperado);
        this.cierre = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        this.estado = "CERRADA";
    }

    public String getMoneda() {
        return moneda;
    }

    public Long getId() {
        return id;
    }

    public String getEstado() {
        return estado;
    }

    public Instant getApertura() {
        return apertura;
    }

    public Instant getCierre() {
        return cierre;
    }

    public BigDecimal getMontoInicial() {
        return montoInicial;
    }

    public BigDecimal getEsperado() {
        return esperado;
    }

    public BigDecimal getContado() {
        return contado;
    }

    public BigDecimal getDiferencia() {
        return diferencia;
    }
}
