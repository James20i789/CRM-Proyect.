package com.jamesrios.crm.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "CATEGORIA")
@AttributeOverride(name = "nombre", column = @Column(name = "NOMBRE", length = 80, nullable = false))
public class Categoria extends MaestroActivo {
}
