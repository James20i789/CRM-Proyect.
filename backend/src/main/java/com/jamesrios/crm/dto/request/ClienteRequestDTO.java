package com.jamesrios.crm.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record ClienteRequestDTO(
        @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Móvil peruano local o número internacional con +. Admite separadores.", example = "987 654 321")
        @Pattern(regexp = "[ ()-]*(?:9(?:[ ()-]*[0-9]){8}|[+][ ()-]*[1-9](?:[ ()-]*[0-9]){1,14})[ ()-]*",
                message = "Indique un móvil peruano o un teléfono internacional con +") String telefono,
        @Size(max = 30) String documento, @PastOrPresent LocalDate cumpleanos,
        @Size(max = 250) String direccion, String preferencias) {
    public ClienteRequestDTO {
        telefono = normalizarTelefono(telefono);
        documento = opcional(documento);
        direccion = opcional(direccion);
        preferencias = opcional(preferencias);
    }

    private static String normalizarTelefono(String valor) {
        String telefono = opcional(valor);
        if (telefono == null) {
            return null;
        }
        String digitos = telefono.replaceAll("[\\s()-]", "");
        return digitos.matches("9[0-9]{8}") ? "+51" + digitos : digitos;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
