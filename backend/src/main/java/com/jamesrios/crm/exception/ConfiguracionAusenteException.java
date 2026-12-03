package com.jamesrios.crm.exception;

public class ConfiguracionAusenteException extends RuntimeException {
    public ConfiguracionAusenteException() {
        super("Falta la configuración inicial del negocio. Ejecute el seed de Oracle.");
    }
}
