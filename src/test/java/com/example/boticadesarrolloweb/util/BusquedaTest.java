package com.example.boticadesarrolloweb.util;

import com.example.boticadesarrolloweb.exception.NegocioException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class BusquedaTest {

    @Test
    void elPatronIgnoraEspaciosYMayusculas() {
        assertEquals("%boticacentral%", Busqueda.patron("  Botica   CENTRAL "));
        assertEquals("%20100070971%", Busqueda.patron("20 1000 70971"));
        assertEquals("%ñandú%", Busqueda.patron("ÑANDÚ"));
    }

    @Test
    void elPatronVacioSignificaSinFiltro() {
        assertNull(Busqueda.patron(null));
        assertNull(Busqueda.patron(""));
        assertNull(Busqueda.patron("   \t "));
    }

    @Test
    void elPatronEscapaLosComodinesDeLike() {
        assertEquals("%100!%%", Busqueda.patron("100%"));
        assertEquals("%a!_b%", Busqueda.patron("a_b"));
        assertEquals("%!!ofertas%", Busqueda.patron("!ofertas"));
    }

    @Test
    void publicoGeneralSeReconoceConVariantes() {
        assertTrue(Busqueda.esPublicoGeneral("Público general"));
        assertTrue(Busqueda.esPublicoGeneral("PUBLICO GENERAL"));
        assertTrue(Busqueda.esPublicoGeneral("  publico   general "));
        assertTrue(Busqueda.esPublicoGeneral("publico"));
        assertTrue(Busqueda.esPublicoGeneral("públ"));
        assertTrue(Busqueda.esPublicoGeneral("público gen"));
    }

    @Test
    void publicoGeneralNoSeConfundeConOtrasBusquedas() {
        assertFalse(Busqueda.esPublicoGeneral(null));
        assertFalse(Busqueda.esPublicoGeneral(""));
        assertFalse(Busqueda.esPublicoGeneral("pub"), "Menos de 4 letras: demasiado corto");
        assertFalse(Busqueda.esPublicoGeneral("general"));
        assertFalse(Busqueda.esPublicoGeneral("publicidad"));
        assertFalse(Busqueda.esPublicoGeneral("publico general sac"));
        assertFalse(Busqueda.esPublicoGeneral("20100070971"));
    }

    @Test
    void elOrdenPorFechaPorDefectoEsMasRecientesPrimero() {
        assertEquals("desc", Busqueda.ordenFecha(null));
        assertEquals("desc", Busqueda.ordenFecha(""));
        assertEquals("desc", Busqueda.ordenFecha("desc"));
        assertEquals("desc", Busqueda.ordenFecha("cualquier cosa"));
        assertEquals("asc", Busqueda.ordenFecha("asc"));
        assertEquals("asc", Busqueda.ordenFecha(" ASC "));
    }

    @Test
    void laFechaIlegibleSeIgnora() {
        assertEquals(LocalDate.of(2026, 11, 30), Busqueda.fecha("2026-11-30"));
        assertEquals(LocalDate.of(2026, 11, 30), Busqueda.fecha(" 2026-11-30 "));
        assertNull(Busqueda.fecha(null));
        assertNull(Busqueda.fecha(""));
        assertNull(Busqueda.fecha("30/11/2026"));
        assertNull(Busqueda.fecha("2026-13-45"));
    }

    @Test
    void elRangoDeFechasSeValida() {
        LocalDate d = LocalDate.of(2026, 11, 10);
        assertDoesNotThrow(() -> Busqueda.validarRango(d, d));
        assertDoesNotThrow(() -> Busqueda.validarRango(d, d.plusDays(1)));
        assertDoesNotThrow(() -> Busqueda.validarRango(null, d));
        assertDoesNotThrow(() -> Busqueda.validarRango(d, null));
        assertDoesNotThrow(() -> Busqueda.validarRango(null, null));
        assertThrows(NegocioException.class, () -> Busqueda.validarRango(d.plusDays(1), d));
    }

    @Test
    void elDiaHastaEntraCompletoPorUnLimiteSuperiorExclusivo() {
        LocalDate d = LocalDate.of(2026, 11, 10);
        assertEquals(LocalDateTime.of(2026, 11, 10, 0, 0), Busqueda.inicio(d));
        assertEquals(LocalDateTime.of(2026, 11, 11, 0, 0), Busqueda.finExclusivo(d));
        assertNull(Busqueda.inicio(null));
        assertNull(Busqueda.finExclusivo(null));
    }
}
