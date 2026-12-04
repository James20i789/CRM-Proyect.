package com.jamesrios.crm.exception;

public class ConflictoNegocioException extends RuntimeException {
    private final String codigo;

    public ConflictoNegocioException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() { return codigo; }
}
