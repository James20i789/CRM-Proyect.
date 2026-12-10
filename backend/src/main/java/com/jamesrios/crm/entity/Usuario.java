package com.jamesrios.crm.entity;

import jakarta.persistence.*;

import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "USUARIO")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "NOMBRE_USUARIO", length = 64, nullable = false)
    private String nombreUsuario;

    @Column(name = "CLAVE_HASH", length = 60, nullable = false)
    private String claveHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ROL_ID", nullable = false)
    private Rol rol;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "ACTIVO", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean activo;

    public Long getId() {
        return id;
    }

    public String getNombreUsuario() {
        return nombreUsuario;
    }

    public String getClaveHash() {
        return claveHash;
    }

    public Rol getRol() {
        return rol;
    }

    public boolean isActivo() {
        return activo;
    }
}
