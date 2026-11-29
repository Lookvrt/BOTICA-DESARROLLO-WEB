package com.example.boticadesarrolloweb.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Única fuente de "hoy" y "ahora" del sistema. La botica opera en hora de Lima (UTC-5, sin horario de
 * verano), así que el vencimiento de un lote, el corte del día de ventas, la expiración de un OTP o el
 * bloqueo de una cuenta no deben depender de la zona horaria del servidor, del contenedor o del equipo
 * donde se corran las pruebas.
 *
 * <p>Es una clase estática (y no un bean con {@code Clock}) porque también la usan entidades
 * ({@code @PrePersist}, {@code isCuentaBloqueada}) y fábricas estáticas ({@code InventarioItemDto.from})
 * que no reciben dependencias por inyección.
 *
 * <p>No usar {@code FechaBotica.hoy()} ni {@code LocalDateTime.now()} sin argumentos en el código de la
 * aplicación: {@code FechaBoticaTest} lo verifica. Los instantes absolutos ({@code Instant.now()},
 * {@code System.currentTimeMillis()}) no dependen de la zona y pueden seguir usándose.
 */
public final class FechaBotica {

    public static final ZoneId ZONA = ZoneId.of("America/Lima");

    private FechaBotica() {
    }

    /** Fecha de hoy en Lima. */
    public static LocalDate hoy() {
        return LocalDate.now(ZONA);
    }

    /** Fecha y hora actuales en Lima (sin zona), tal como se guardan en las columnas DATETIME. */
    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA);
    }
}