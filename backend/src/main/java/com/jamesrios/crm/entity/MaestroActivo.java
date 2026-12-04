package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import org.hibernate.type.NumericBooleanConverter;

@MappedSuperclass
public abstract class MaestroActivo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Column(name = "NOMBRE", length = 120, nullable = false)
    private String nombre;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "ACTIVO", columnDefinition = "NUMBER(1)", nullable = false)
    private boolean activo = true;

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public boolean isActivo() { return activo; }
    public void nombrar(String nombre) { this.nombre = nombre.strip(); }
    public void desactivar() { activo = false; }
}
