package com.example.boticadesarrolloweb.enums;

import lombok.AccessLevel;
import lombok.Getter;

import java.util.Optional;

/**
 * Roles del sistema. Cada rol conoce su pantalla de inicio, que es el único lugar donde se decide a dónde
 * se envía al usuario tras iniciar sesión (login con clave, verificación OTP y Google OAuth2).
 */
@Getter
public enum Rol {
    ADMINISTRADOR("Administrador", "/dashboard"),
    VENDEDOR("Vendedor", "/punto-de-venta"),
    ALMACENERO("Almacenero", "/compras");

    private static final String PREFIJO_AUTORIDAD = "ROLE_";

    private final String descripcion;

    @Getter(AccessLevel.NONE)
    private final String rutaInicio;

    Rol(String descripcion, String rutaInicio) {
        this.descripcion = descripcion;
        this.rutaInicio = rutaInicio;
    }

    /** Ruta a la que se envía al usuario justo después de iniciar sesión (ej. {@code /compras}). */
    public String rutaInicio() {
        return rutaInicio;
    }

    /** Lo mismo como retorno de un controlador MVC (ej. {@code redirect:/compras}). */
    public String redireccion() {
        return "redirect:" + rutaInicio;
    }

    /** Convierte una autoridad de Spring Security ({@code ROLE_VENDEDOR}) en su {@link Rol}; vacío si no aplica. */
    public static Optional<Rol> desdeAutoridad(String autoridad) {
        if (autoridad == null || !autoridad.startsWith(PREFIJO_AUTORIDAD)) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(autoridad.substring(PREFIJO_AUTORIDAD.length())));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}