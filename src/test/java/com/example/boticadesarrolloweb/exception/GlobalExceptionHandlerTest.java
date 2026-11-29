package com.example.boticadesarrolloweb.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prueba unitaria del advice con un controlador falso (sin Spring Boot ni BD). */
class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ControladorDePrueba())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void errorDeNegocioEnFormularioRedirigeAlModuloConMensajeFlash() throws Exception {
        mvc.perform(post("/ventas/anular/5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ventas"))
                .andExpect(flash().attribute("error", "La venta ya está anulada."));
    }

    @Test
    void errorDeNegocioAlAbrirUnaEdicionVuelveALaListaDelModulo() throws Exception {
        mvc.perform(get("/compras/editar/9"))
                .andExpect(redirectedUrl("/compras"))
                .andExpect(flash().attribute("error", "Compra no encontrada"));
    }

    @Test
    void errorDeNegocioEnRutaApiResponde400ConJson() throws Exception {
        mvc.perform(post("/punto-de-venta/api/registrar"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(containsString("\"error\":\"Stock insuficiente\"")));
    }

    @Test
    void peticionQueAceptaSoloJsonRecibeJsonAunqueLaRutaNoTengaApi() throws Exception {
        mvc.perform(get("/inventario/consulta").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("\"error\":\"Dato inválido\"")));
    }

    @Test
    void violacionDeIntegridadMuestraUnMensajeAmigable() throws Exception {
        mvc.perform(post("/usuarios/falla-bd"))
                .andExpect(redirectedUrl("/usuarios"))
                .andExpect(flash().attribute("error", GlobalExceptionHandler.MENSAJE_INTEGRIDAD));
    }

    @Test
    void errorInesperadoEnFormularioNoExponeElDetalleTecnico() throws Exception {
        mvc.perform(post("/clientes/bug"))
                .andExpect(redirectedUrl("/clientes"))
                .andExpect(flash().attribute("error", GlobalExceptionHandler.MENSAJE_INESPERADO));
    }

    @Test
    void errorInesperadoEnApiResponde500ConMensajeGenerico() throws Exception {
        mvc.perform(get("/ventas/api/bug"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString(GlobalExceptionHandler.MENSAJE_INESPERADO)))
                .andExpect(content().string(not(containsString("bug interno"))));
    }

    @Test
    void accesoDenegadoNoSeCapturaYLlegaALaSeguridad() {
        Exception ex = assertThrows(Exception.class, () -> mvc.perform(get("/alertas/prohibido")));
        assertInstanceOf(AccessDeniedException.class, raiz(ex));
    }

    @Test
    void parametroMalFormadoSigueSiendo400DeSpringMvc() throws Exception {
        mvc.perform(get("/ventas/numero/abc")).andExpect(status().isBadRequest());
    }

    private static Throwable raiz(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    @Controller
    static class ControladorDePrueba {

        @PostMapping("/ventas/anular/{id}")
        String anular(@PathVariable Integer id) {
            throw new VentaException("La venta ya está anulada.");
        }

        @GetMapping("/compras/editar/{id}")
        String editar(@PathVariable Integer id) {
            throw new CompraException("Compra no encontrada");
        }

        @PostMapping("/punto-de-venta/api/registrar")
        @ResponseBody
        String registrar() {
            throw new VentaException("Stock insuficiente");
        }

        @GetMapping("/inventario/consulta")
        @ResponseBody
        String consulta() {
            throw new NegocioException("Dato inválido");
        }

        @PostMapping("/usuarios/falla-bd")
        String fallaBd() {
            throw new DataIntegrityViolationException("fk_usuario");
        }

        @PostMapping("/clientes/bug")
        String bug() {
            throw new IllegalStateException("bug interno");
        }

        @GetMapping("/ventas/api/bug")
        @ResponseBody
        String bugApi() {
            throw new IllegalStateException("bug interno");
        }

        @GetMapping("/alertas/prohibido")
        String prohibido() {
            throw new AccessDeniedException("sin permiso");
        }

        @GetMapping("/ventas/numero/{n}")
        String numero(@PathVariable Integer n) {
            return "x";
        }
    }
}