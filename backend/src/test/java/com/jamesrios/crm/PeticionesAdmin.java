package com.jamesrios.crm;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Contexto de los contratos funcionales de U1, incluidas peticiones desde otros hilos. */
@TestConfiguration
class PeticionesAdmin {
    @Bean
    MockMvcBuilderCustomizer comoAdministrador() {
        var operador = jwt()
                .jwt(j -> j.subject("operador-prueba").claim("uid", 1L).claim("rol", "ADMIN"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        return builder -> builder.defaultRequest(get("/").with(operador));
    }
}
