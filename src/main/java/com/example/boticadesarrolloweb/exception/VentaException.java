package com.example.boticadesarrolloweb.exception;

/** Error de negocio del módulo de ventas y punto de venta. */
public class VentaException extends NegocioException {

    public VentaException(String mensaje) {
        super(mensaje);
    }
}