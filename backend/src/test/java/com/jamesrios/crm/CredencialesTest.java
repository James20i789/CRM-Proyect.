package com.jamesrios.crm;

import static org.junit.jupiter.api.Assertions.*;

import com.jamesrios.crm.dto.request.LoginRequestDTO;
import com.jamesrios.crm.dto.response.SesionResponseDTO;
import com.jamesrios.crm.dto.response.UsuarioResponseDTO;
import com.jamesrios.crm.entity.Rol.Codigo;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

class CredencialesTest {
    @Test
    void lasRepresentacionesDeLogNoRevelanCredenciales() {
        String usuario = UUID.randomUUID().toString();
        String clave = UUID.randomUUID().toString();
        String token = UUID.randomUUID().toString();
        var login = new LoginRequestDTO(usuario, clave);
        var sesion = new SesionResponseDTO(
                token, Instant.now(), new UsuarioResponseDTO(1, usuario, Codigo.ADMIN));

        assertFalse(login.toString().contains(usuario));
        assertFalse(login.toString().contains(clave));
        assertFalse(sesion.toString().contains(usuario));
        assertFalse(sesion.toString().contains(token));
    }
}
