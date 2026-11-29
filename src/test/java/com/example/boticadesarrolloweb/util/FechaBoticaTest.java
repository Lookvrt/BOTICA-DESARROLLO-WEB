package com.example.boticadesarrolloweb.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Prueba unitaria pura (sin Spring ni BD). */
class FechaBoticaTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Test
    void ahoraYHoyNoDependenDeLaZonaDeLaJvm() {
        TimeZone original = TimeZone.getDefault();
        try {
            // UTC+14: unas 19 horas por delante de Lima; con el reloj de la JVM la fecha saldría otro día
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));

            LocalDateTime lima = LocalDateTime.now(LIMA);
            assertTrue(Duration.between(lima, FechaBotica.ahora()).abs().getSeconds() < 5,
                    "ahora() debe ser la hora de Lima aunque la JVM esté en otra zona");

            // Control: confirma que el cambio de zona por defecto sí habría desplazado el reloj de la JVM
            assertTrue(Duration.between(LocalDateTime.now(), lima).abs().toHours() >= 18,
                    "La prueba no está cambiando la zona por defecto");

            LocalDate antes = LocalDate.now(LIMA);
            LocalDate hoy = FechaBotica.hoy();
            LocalDate despues = LocalDate.now(LIMA);
            assertTrue(!hoy.isBefore(antes) && !hoy.isAfter(despues), "hoy() debe ser la fecha de Lima");
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void laZonaEsLima() {
        assertEquals(LIMA, FechaBotica.ZONA);
    }

    /**
     * Guarda del estándar: el código de la aplicación obtiene "hoy" y "ahora" solo de FechaBotica.
     * Si falla, reemplaza el reloj sin zona por FechaBotica.hoy() / FechaBotica.ahora().
     */
    @Test
    void ningunCodigoDeProduccionUsaElRelojDeLaJvm() throws IOException {
        Path raiz = Path.of("src/main/java");
        assumeTrue(Files.isDirectory(raiz), "Se ejecuta desde la raíz del proyecto");
        Pattern relojSinZona = Pattern.compile(
                "\\b(LocalDate|LocalDateTime|LocalTime|YearMonth|OffsetDateTime|ZonedDateTime)\\.now\\(\\s*\\)");

        List<String> infracciones;
        try (Stream<Path> archivos = Files.walk(raiz)) {
            infracciones = archivos
                    .filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> !f.getFileName().toString().equals("FechaBotica.java"))
                    .flatMap(f -> infraccionesDe(f, relojSinZona))
                    .toList();
        }
        assertTrue(infracciones.isEmpty(), "Relojes sin zona fija: " + infracciones);
        assertTrue(Files.exists(raiz.resolve("com/example/boticadesarrolloweb/util/FechaBotica.java")));
    }

    private static Stream<String> infraccionesDe(Path archivo, Pattern patron) {
        try {
            List<String> lineas = Files.readAllLines(archivo);
            return IntStream.range(0, lineas.size())
                    .filter(i -> patron.matcher(lineas.get(i)).find())
                    .mapToObj(i -> archivo.getFileName() + ":" + (i + 1));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
