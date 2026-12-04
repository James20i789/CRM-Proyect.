package com.jamesrios.crm.dto.response;

import java.time.LocalDate;

public record ClienteResponseDTO(long id, String nombre, String telefono, String documento,
                                 LocalDate cumpleanos, String direccion, String preferencias, boolean activo) {
}
