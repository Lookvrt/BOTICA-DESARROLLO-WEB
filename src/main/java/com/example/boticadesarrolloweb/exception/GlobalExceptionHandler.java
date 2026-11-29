package com.example.boticadesarrolloweb.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Manejo centralizado de errores de los controladores. Distingue dos tipos de petición:
 * <ul>
 *   <li><b>API / JSON</b> (ruta con {@code /api/} o {@code Accept: application/json}): responde
 *       {@code {"error": "..."}} con el código HTTP que corresponde.</li>
 *   <li><b>Formulario MVC</b>: guarda el mensaje como atributo flash {@code error} y redirige a la
 *       pantalla del módulo (primer tramo de la ruta: {@code /ventas/anular/5} vuelve a {@code /ventas}).</li>
 * </ul>
 *
 * <p>Los controladores que necesitan volver a pintar un formulario con lo que el usuario escribió
 * (ventas, compras, clientes, proveedores) siguen capturando {@link NegocioException} localmente; todo lo
 * demás llega aquí.
 *
 * <p>Deliberadamente no hay un {@code catch} global de {@code Exception}: las excepciones propias de
 * Spring y de la seguridad (404, 405, 400 por parámetros mal formados, acceso denegado...) se vuelven a
 * lanzar para que las resuelvan sus mecanismos habituales y no se conviertan en un redirect con
 * "error inesperado".
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    static final String ATRIBUTO_ERROR = "error";
    static final String MENSAJE_INESPERADO = "Ocurrió un error inesperado. Intenta nuevamente.";
    static final String MENSAJE_INTEGRIDAD =
            "No se pudo completar la operación: el registro está duplicado o tiene datos asociados.";

    private static final Pattern RUTA_BASE_VALIDA = Pattern.compile("^/[A-Za-z0-9_-]+$");

    /** Regla de negocio incumplida: el mensaje ya está pensado para el usuario. */
    @ExceptionHandler(NegocioException.class)
    public Object negocio(NegocioException ex, HttpServletRequest request) {
        log.debug("Regla de negocio en {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        return responder(request, HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /** Duplicados o claves foráneas que la base de datos rechazó. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Object integridad(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Violación de integridad en {} {}: {}", request.getMethod(), request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        return responder(request, HttpStatus.CONFLICT, MENSAJE_INTEGRIDAD);
    }

    /** Cualquier otro fallo no previsto: se registra completo y al usuario se le da un mensaje genérico. */
    @ExceptionHandler(RuntimeException.class)
    public Object inesperada(RuntimeException ex, HttpServletRequest request) {
        if (esDeInfraestructuraWeb(ex)) {
            throw ex; // que lo resuelva Spring MVC / Spring Security como siempre
        }
        log.error("Error no controlado en {} {}", request.getMethod(), request.getRequestURI(), ex);
        return responder(request, HttpStatus.INTERNAL_SERVER_ERROR, MENSAJE_INESPERADO);
    }

    private static boolean esDeInfraestructuraWeb(RuntimeException ex) {
        return ex instanceof AccessDeniedException
                || ex instanceof AuthenticationException
                || ex instanceof ErrorResponse
                || ex instanceof TypeMismatchException
                || ex instanceof HttpMessageConversionException;
    }

    private Object responder(HttpServletRequest request, HttpStatus estado, String mensaje) {
        String texto = (mensaje != null && !mensaje.isBlank()) ? mensaje : MENSAJE_INESPERADO;
        if (esPeticionApi(request)) {
            return ResponseEntity.status(estado).body(Map.of(ATRIBUTO_ERROR, texto));
        }
        RequestContextUtils.getOutputFlashMap(request).put(ATRIBUTO_ERROR, texto);
        return "redirect:" + rutaDelModulo(request);
    }

    static boolean esPeticionApi(HttpServletRequest request) {
        if (request.getRequestURI().contains("/api/")) {
            return true;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null
                && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    /** Primer tramo de la ruta sin el contexto ({@code /ventas/anular/5} → {@code /ventas}); si no es seguro, "/". */
    static String rutaDelModulo(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        int fin = ruta.indexOf('/', 1);
        String base = fin > 0 ? ruta.substring(0, fin) : ruta;
        return RUTA_BASE_VALIDA.matcher(base).matches() ? base : "/";
    }
}