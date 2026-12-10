package com.jamesrios.crm.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "ROL")
public class Rol {
    public enum Codigo {
        ADMIN,
        CAJERO,
        MESERO_VENDEDOR,
        COCINA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", precision = 12)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "CODIGO", length = 20, nullable = false)
    private Codigo codigo;

    public Codigo getCodigo() {
        return codigo;
    }
}
