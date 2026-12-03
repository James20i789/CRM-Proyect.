package com.jamesrios.crm.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "CRM + Gestión de Ventas", version = "v1",
        description = "U1.S1 · Salud de Oracle y configuración del negocio"))
public class OpenApiConfig {
}
