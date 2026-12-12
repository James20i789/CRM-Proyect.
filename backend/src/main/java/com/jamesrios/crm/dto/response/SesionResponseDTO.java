package com.jamesrios.crm.dto.response;

import java.time.Instant;

public record SesionResponseDTO(String accessToken, Instant expiraEn, UsuarioResponseDTO cuenta) {
    @Override
    public String toString() {
        return "SesionResponseDTO[credenciales protegidas]";
    }
}
