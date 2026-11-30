package com.example.boticadesarrolloweb.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un contexto real: demuestra que spring.factories registra la guarda y que el datasource es de pruebas. */
@SpringBootTest
class GuardaBdPruebasRegistradaTest {

    @Autowired Environment env;

    @Test
    void laGuardaSeEjecutoAlArrancarElContexto() {
        assertTrue(GuardaBdPruebas.EJECUCIONES.get() > 0,
                "GuardaBdPruebas no está registrada en META-INF/spring.factories de los tests");
        assertDoesNotThrow(() -> GuardaBdPruebas.validar(env.getProperty("spring.datasource.url")));
    }
}