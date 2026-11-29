package com.example.boticadesarrolloweb.exception;

/**
 * Error de regla de negocio cuyo mensaje es apto para mostrarse tal cual al usuario (stock insuficiente,
 * RUC duplicado, venta ya anulada...). Es la base de las excepciones de negocio del sistema: los servicios
 * la lanzan y el {@link GlobalExceptionHandler} la convierte en el aviso o la respuesta JSON que
 * corresponda, así que los controladores no necesitan repetir {@code try/catch} por cada operación.
 *
 * <p>Solo debe llevar mensajes pensados para el usuario final: nunca detalles técnicos ni datos internos.
 */
public class NegocioException extends RuntimeException {

    public NegocioException(String mensaje) {
        super(mensaje);
    }

    public NegocioException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}