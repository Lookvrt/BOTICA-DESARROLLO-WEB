package com.example.boticadesarrolloweb.exception;

/** Error de negocio del módulo de clientes. */
public class ClienteException extends NegocioException {

    public ClienteException(String mensaje) {
        super(mensaje);
    }
}