package com.example.boticadesarrolloweb.exception;

/** Error de negocio del módulo de compras. */
public class CompraException extends NegocioException {

    public CompraException(String mensaje) {
        super(mensaje);
    }
}