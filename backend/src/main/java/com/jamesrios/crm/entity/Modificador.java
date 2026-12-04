package com.jamesrios.crm.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "MODIFICADOR")
@AttributeOverride(name = "nombre", column = @Column(name = "NOMBRE", length = 80, nullable = false))
public class Modificador extends MaestroActivo {
}
