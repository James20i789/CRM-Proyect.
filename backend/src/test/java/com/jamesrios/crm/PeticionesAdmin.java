package com.jamesrios.crm;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Contexto de los contratos funcionales de U1, incluidas peticiones desde otros hilos. */
@TestConfiguration
class PeticionesAdmin {
    @Bean
    MockMvcBuilderCustomizer comoAdministrador() {
        return builder ->
                builder.defaultRequest(get("/").with(user("operador-prueba").roles("ADMIN")));
    }
}
