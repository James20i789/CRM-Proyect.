package com.jamesrios.crm;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.SecureRandom;
import java.util.Base64;

abstract class ClaveJwtPrueba {
    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registro) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String clave = Base64.getEncoder().encodeToString(bytes);
        registro.add("seguridad.jwt-clave", () -> clave);
    }
}
