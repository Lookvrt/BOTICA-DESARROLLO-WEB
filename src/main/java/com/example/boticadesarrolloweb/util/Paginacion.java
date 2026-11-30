package com.example.boticadesarrolloweb.util;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Function;

/**
 * Paginación común de los listados: tamaño de página fijo y enlaces que conservan los filtros.
 * En la URL la página se numera desde 1 (parámetro {@code pagina}); Spring Data la numera desde 0.
 */
public final class Paginacion {

    /** Filas por página en todos los listados. */
    public static final int TAMANO = 10;

    /** Tope defensivo para que un {@code ?pagina=999999999} no genere un desplazamiento absurdo. */
    private static final int PAGINA_MAXIMA = 1_000_000;

    private Paginacion() {
    }

    /** Pageable de la página pedida (1 = primera). Valores nulos, cero o negativos caen en la primera. */
    public static Pageable de(Integer pagina) {
        int numero = (pagina == null || pagina < 1) ? 0 : Math.min(pagina, PAGINA_MAXIMA) - 1;
        return PageRequest.of(numero, TAMANO);
    }

    /**
     * Ejecuta la consulta con la página pedida. Si esa página ya no existe (p. ej. se aplicó un filtro que
     * deja menos resultados) repite la consulta con la última página válida en vez de mostrar una tabla vacía.
     */
    public static <T> Page<T> consultar(Integer pagina, Function<Pageable, Page<T>> consulta) {
        Page<T> resultado = consulta.apply(de(pagina));
        if (resultado.getTotalPages() > 0 && resultado.getNumber() >= resultado.getTotalPages()) {
            resultado = consulta.apply(PageRequest.of(resultado.getTotalPages() - 1, TAMANO));
        }
        return resultado;
    }

    /**
     * Prefijo de los enlaces de página, p. ej. {@code /inventario?q=para%20cetamol&stock=NORMAL&}; la vista le
     * añade {@code pagina=N}. Los parámetros nulos o vacíos se omiten y los valores se codifican.
     */
    public static String base(String ruta, Map<String, ?> filtros) {
        StringBuilder url = new StringBuilder(ruta).append('?');
        filtros.forEach((nombre, valor) -> {
            if (valor != null && !valor.toString().isBlank()) {
                url.append(nombre).append('=')
                        .append(UriUtils.encode(valor.toString(), StandardCharsets.UTF_8)).append('&');
            }
        });
        return url.toString();
    }
}