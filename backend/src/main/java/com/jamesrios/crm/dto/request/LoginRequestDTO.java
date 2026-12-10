package com.jamesrios.crm.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.*;

import java.nio.charset.StandardCharsets;

public record LoginRequestDTO(
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{1,64}") String usuario,
        @NotBlank @Size(max = 72) String clave) {
    @JsonIgnore
    @AssertTrue(message = "La contraseña supera los 72 bytes permitidos por BCrypt.")
    public boolean isLongitudValida() {
        return clave == null || clave.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @Override
    public String toString() {
        return "LoginRequestDTO[credenciales protegidas]";
    }
}
