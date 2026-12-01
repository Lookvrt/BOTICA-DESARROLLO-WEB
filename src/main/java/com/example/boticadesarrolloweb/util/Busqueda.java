package com.example.boticadesarrolloweb.util;

import com.example.boticadesarrolloweb.exception.NegocioException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Normalización común de los buscadores y filtros por fecha de Clientes, Ventas y Compras.
 * <p>
 * La búsqueda ignora mayúsculas/minúsculas y TODOS los espacios (del texto escrito y de la columna, esta última con
 * {@code REPLACE(col, ' ', '')} en la consulta), como ya hacían Compras, Proveedores y Usuarios. Además escapa los
 * comodines de LIKE ({@code %}, {@code _}) para que el usuario no los use sin querer: las consultas deben
 * declarar {@code ESCAPE '!'}.
 */
public final class Busqueda {

    /** Carácter de escape de LIKE: se usa en las consultas como {@code ESCAPE '!'} (el backslash da problemas en MySQL). */
    public static final char ESCAPE = '!';

    private static final String PUBLICO_GENERAL = "publicogeneral";
    private static final int MINIMO_PUBLICO_GENERAL = 4;

    private Busqueda() {
    }

    /**
     * Patrón LIKE ({@code %texto%}) listo para comparar contra una columna sin espacios y en minúsculas, o
     * {@code null} si no se escribió nada (la consulta lo trata como «sin filtro»).
     */
    public static String patron(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        if (limpio.isEmpty()) {
            return null;
        }
        String escapado = limpio.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escapado + "%";
    }

    /**
     * true si lo escrito corresponde a «Público general» (las boletas del Punto de Venta, que no tienen cliente):
     * sin tildes, sin espacios y de al menos 4 letras, así «publico», «público gen» o «PUBLICO GENERAL» valen.
     */
    public static boolean esPublicoGeneral(String texto) {
        if (texto == null) {
            return false;
        }
        String limpio = sinTildes(texto).replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        return limpio.length() >= MINIMO_PUBLICO_GENERAL && PUBLICO_GENERAL.startsWith(limpio);
    }

    public static String sinTildes(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Orden por fecha: «asc» = más antiguas primero; cualquier otro valor = más recientes primero (por defecto). */
    public static String ordenFecha(String orden) {
        return "asc".equalsIgnoreCase(orden == null ? null : orden.trim()) ? "asc" : "desc";
    }

    /** Fecha {@code yyyy-MM-dd} del input date; vacía o ilegible se ignora (null) en lugar de romper la página. */
    public static LocalDate fecha(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(texto.trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /** «Desde» no puede ser posterior a «Hasta» (cualquiera de los dos puede faltar). */
    public static void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new NegocioException("La fecha «Desde» no puede ser posterior a la fecha «Hasta».");
        }
    }

    /** Primer instante de la fecha «Desde» (inclusive). */
    public static LocalDateTime inicio(LocalDate desde) {
        return desde == null ? null : desde.atStartOfDay();
    }

    /** Límite superior EXCLUSIVO de «Hasta»: el inicio del día siguiente, para que el día «Hasta» entre completo. */
    public static LocalDateTime finExclusivo(LocalDate hasta) {
        return hasta == null ? null : hasta.plusDays(1).atStartOfDay();
    }
}
