package com.jamesrios.crm.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "CLIENTE")
public class Cliente extends MaestroActivo {
    @Column(name = "TELEFONO", length = 20, unique = true)
    private String telefono;

    @Column(name = "DOCUMENTO", length = 30)
    private String documento;

    @Column(name = "CUMPLEANOS")
    private LocalDate cumpleanos;

    @Column(name = "DIRECCION", length = 250)
    private String direccion;

    @Lob
    @Column(name = "PREFERENCIAS")
    private String preferencias;

    public void actualizarPerfil(String telefono, String documento, LocalDate cumpleanos,
                                 String direccion, String preferencias) {
        this.telefono = telefono;
        this.documento = documento;
        this.cumpleanos = cumpleanos;
        this.direccion = direccion;
        this.preferencias = preferencias;
    }

    public String getTelefono() { return telefono; }
    public String getDocumento() { return documento; }
    public LocalDate getCumpleanos() { return cumpleanos; }
    public String getDireccion() { return direccion; }
    public String getPreferencias() { return preferencias; }
}
