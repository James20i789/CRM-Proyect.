package com.jamesrios.crm.exception;

public class RecursoAusenteException extends RuntimeException {
    public RecursoAusenteException(String recurso, long id) {
        super("No se encontró un registro activo de " + recurso + " con ID " + id + ".");
    }
}
