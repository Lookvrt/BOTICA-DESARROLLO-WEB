package com.example.boticadesarrolloweb.support;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guarda de seguridad de las pruebas: aborta el arranque de cualquier contexto de Spring cuyo
 * datasource no apunte a un esquema que termine en {@code _test}.
 * <p>
 * Las pruebas usan {@code ddl-auto=create-drop} y algunas hacen commits reales, así que si alguien
 * define {@code SPRING_DATASOURCE_URL}, activa el perfil {@code local} o apunta {@code TEST_DB_URL}
 * a la base de producción (Aiven), esta guarda evita que se borre o ensucie. Se registra en
 * {@code src/test/resources/META-INF/spring.factories}.
 */
public class GuardaBdPruebas implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Pattern ESQUEMA = Pattern.compile("^jdbc:mysql://[^/]+/([^?;]+)");
    private static final String SUFIJO = "_test";

    /** Cuántas veces se ejecutó la guarda (lo usa una prueba para comprobar que está registrada). */
    static final AtomicInteger EJECUCIONES = new AtomicInteger();

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        validar(context.getEnvironment().getProperty("spring.datasource.url"));
        EJECUCIONES.incrementAndGet();
    }

    /** Lanza {@link IllegalStateException} si la URL no es de un esquema de pruebas. */
    public static void validar(String url) {
        if (url == null || url.isBlank()) {
            throw rechazo("no hay spring.datasource.url definida", url);
        }
        if (url.toLowerCase(Locale.ROOT).contains("aivencloud")) {
            throw rechazo("apunta a Aiven (producción)", url);
        }
        Matcher m = ESQUEMA.matcher(url.trim());
        if (!m.find()) {
            throw rechazo("no se pudo leer el nombre del esquema", url);
        }
        String esquema = m.group(1);
        if (!esquema.toLowerCase(Locale.ROOT).endsWith(SUFIJO)) {
            throw rechazo("el esquema '" + esquema + "' no termina en '" + SUFIJO + "'", url);
        }
    }

    private static IllegalStateException rechazo(String motivo, String url) {
        return new IllegalStateException("PRUEBAS ABORTADAS: la base de datos no es segura para las pruebas ("
                + motivo + "). URL: " + ocultarCredenciales(url)
                + ". Usa un esquema local que termine en '_test' (variable TEST_DB_URL).");
    }

    private static String ocultarCredenciales(String url) {
        return url == null ? "null" : url.replaceAll("(?i)(password|user)=[^&;]*", "$1=***");
    }
}