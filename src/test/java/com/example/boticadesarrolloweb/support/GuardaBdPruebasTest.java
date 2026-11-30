package com.example.boticadesarrolloweb.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuardaBdPruebasTest {

    @Test
    void aceptaEsquemasQueTerminanEnTest() {
        assertDoesNotThrow(() -> GuardaBdPruebas.validar(
                "jdbc:mysql://localhost:3306/botica_test?createDatabaseIfNotExist=true&serverTimezone=America/Lima"));
        assertDoesNotThrow(() -> GuardaBdPruebas.validar("jdbc:mysql://127.0.0.1/otra_TEST"));
    }

    @Test
    void rechazaLaBaseDeProduccionDeAiven() {
        var ex = assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar(
                "jdbc:mysql://botica-mysql-3030c265-duck-7a64.a.aivencloud.com:19911/defaultdb?ssl-mode=REQUIRED"));
        assertTrue(ex.getMessage().contains("PRUEBAS ABORTADAS"));
    }

    @Test
    void rechazaAivenAunqueElEsquemaTermineEnTest() {
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar(
                "jdbc:mysql://host.a.aivencloud.com:19911/botica_test"));
    }

    @Test
    void rechazaEsquemasSinElSufijo() {
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar("jdbc:mysql://localhost:3306/botica"));
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar("jdbc:mysql://localhost:3306/test_botica"));
    }

    @Test
    void rechazaUrlsVaciasOIlegibles() {
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar(null));
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar("  "));
        assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar("jdbc:h2:mem:botica_test"));
    }

    @Test
    void elMensajeNoFiltraCredenciales() {
        var ex = assertThrows(IllegalStateException.class, () -> GuardaBdPruebas.validar(
                "jdbc:mysql://localhost:3306/botica?user=root&password=secreto"));
        assertFalse(ex.getMessage().contains("secreto"));
    }
}