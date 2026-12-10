package com.jamesrios.crm.exception;

import org.springframework.security.core.AuthenticationException;

public class IdentidadNoDisponibleException extends AuthenticationException {
    public IdentidadNoDisponibleException(Throwable causa) {
        super("No se pudo verificar la cuenta en Oracle.", causa);
    }
}
