package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.support.DatosPrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vistas paginadas de Inventario, Proveedores y Usuarios: totales, rango mostrado y enlaces que conservan filtros. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListadosPaginadosControllerTest {

    private static final RequestPostProcessor ADMIN = user("admin-prueba").roles("ADMINISTRADOR");

    @Autowired MockMvc mvc;
    @Autowired DatosPrueba datos;

    @Test
    void inventarioMuestraLaSegundaPaginaYConservaLosFiltrosEnLosEnlaces() throws Exception {
        String pref = "INV" + DatosPrueba.sufijo();
        for (int i = 0; i < 23; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, 100);
        }

        mvc.perform(get("/inventario").param("q", pref).param("stock", "NORMAL").param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase", "/inventario?q=" + pref + "&stock=NORMAL&"))
                .andExpect(content().string(containsString("Mostrando 11–20 de 23")))
                .andExpect(content().string(containsString("23 productos registrados")))
                .andExpect(content().string(containsString("q=" + pref)))
                .andExpect(content().string(containsString("pagina=3")));
    }

    @Test
    void inventarioConUnaSolaPaginaNoDibujaLosControles() throws Exception {
        datos.productoConLotes("UNICO", 5, 0, 100);

        mvc.perform(get("/inventario").param("q", "UNICO").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Mostrando "))));
    }

    @Test
    void inventarioConPaginaInvalidaMuestraLaPrimera() throws Exception {
        String pref = "INV" + DatosPrueba.sufijo();
        for (int i = 0; i < 12; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, 100);
        }

        mvc.perform(get("/inventario").param("q", pref).param("pagina", "-3").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mostrando 1–10 de 12")));
        mvc.perform(get("/inventario").param("q", pref).param("pagina", "abc").with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inventarioLasTarjetasContabilizanTodosLosProductosAunConFiltro() throws Exception {
        datos.productoConLotes("TARJ-A", 5, 0, 0);
        datos.productoConLotes("TARJ-B", 5, 0, 100);

        mvc.perform(get("/inventario").param("q", "TARJ-A").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("totalProductos", 2L))
                .andExpect(model().attribute("totalAgotados", 1L))
                .andExpect(model().attribute("totalEnStock", 1L));
    }

    @Test
    void proveedoresMuestraLaSegundaPaginaYConservaElOrden() throws Exception {
        for (int i = 0; i < 12; i++) {
            datos.proveedor();
        }

        mvc.perform(get("/proveedores").param("orden", "desc").param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase", "/proveedores?orden=desc&"))
                .andExpect(content().string(containsString("Mostrando 11–12 de 12")))
                .andExpect(content().string(containsString("12 proveedores registrados")));
    }

    @Test
    void usuariosMuestraLaSegundaPaginaConElTotalCorrecto() throws Exception {
        for (int i = 0; i < 12; i++) {
            datos.administrador();
        }

        mvc.perform(get("/usuarios").param("q", "usuario").param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase", "/usuarios?q=usuario&"))
                .andExpect(model().attribute("totalUsuarios", 12L))
                .andExpect(content().string(containsString("Mostrando 11–12 de 12")));
    }
}