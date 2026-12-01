package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.repository.ClienteRepository;
import com.example.boticadesarrolloweb.repository.VentaRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vistas de Ventas, Compras y Clientes: filtros, botón de orden por fecha, paginación y enlaces que conservan filtros. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListadosBusquedaControllerTest {

    private static final RequestPostProcessor ADMIN = user("admin-prueba").roles("ADMINISTRADOR");

    @Autowired MockMvc mvc;
    @Autowired DatosPrueba datos;
    @Autowired VentaRepository ventaRepository;
    @Autowired ClienteRepository clienteRepository;

    private UsuarioEntity usuario;

    @BeforeEach
    void crearUsuario() {
        usuario = datos.administrador();
    }

    private VentaEntity venta(ClienteEntity cliente, LocalDateTime fecha) {
        return ventaRepository.save(VentaEntity.builder()
                .usuario(usuario).cliente(cliente).fechaVenta(fecha)
                .tipoComprobante(cliente == null ? "BOLETA" : "FACTURA")
                .numeroComprobante("T-" + DatosPrueba.sufijo()).build());
    }

    // ── Ventas ──

    @Test
    void ventasPublicoGeneralFiltraLasBoletasDelPos() throws Exception {
        ClienteEntity c = datos.cliente();
        c.setRazonSocial("Cliente De Factura Unica");
        clienteRepository.save(c);
        venta(c, FechaBotica.ahora());
        venta(null, FechaBotica.ahora());

        mvc.perform(get("/ventas").param("q", "Público general").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("pagina", org.hamcrest.Matchers.hasProperty("totalElements", org.hamcrest.Matchers.is(1L))))
                .andExpect(content().string(containsString("1 ventas registradas")))
                .andExpect(content().string(not(containsString("Cliente De Factura Unica</span>"))));
    }

    @Test
    void ventasPorDefectoMuestraMasRecientesYElBotonAlternaElOrden() throws Exception {
        mvc.perform(get("/ventas").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("orden", "desc"))
                .andExpect(content().string(containsString("Más recientes")))
                .andExpect(content().string(containsString("name=\"desde\"")))
                .andExpect(content().string(containsString("name=\"hasta\"")));

        mvc.perform(get("/ventas").param("orden", "asc").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("orden", "asc"))
                .andExpect(content().string(containsString("Más antiguas")));
    }

    @Test
    void ventasConRangoInvertidoVuelveAlListadoConUnMensaje() throws Exception {
        mvc.perform(get("/ventas").param("desde", "2026-11-30").param("hasta", "2026-11-01").with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ventas"))
                .andExpect(flash().attribute("error", containsString("Desde")));
    }

    @Test
    void ventasUnaFechaIlegibleSeIgnoraEnLugarDeRomperLaPagina() throws Exception {
        mvc.perform(get("/ventas").param("desde", "ayer").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("desde"));
    }

    @Test
    void ventasPaginaConservaBusquedaFechasYOrdenEnLosEnlaces() throws Exception {
        LocalDate dia = FechaBotica.hoy().minusDays(3);
        for (int i = 0; i < 12; i++) {
            venta(null, dia.atTime(10, i));
        }

        mvc.perform(get("/ventas").param("q", "publico").param("desde", dia.toString())
                        .param("hasta", dia.toString()).param("orden", "asc").param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase",
                        "/ventas?q=publico&desde=" + dia + "&hasta=" + dia + "&orden=asc&"))
                .andExpect(content().string(containsString("Mostrando 11–12 de 12")))
                .andExpect(content().string(containsString("pagina=1")));
    }

    // ── Compras ──

    @Test
    void comprasTieneFechasYElBotonDeOrdenEsPorFecha() throws Exception {
        mvc.perform(get("/compras").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("orden", "desc"))
                .andExpect(content().string(containsString("Más recientes")))
                .andExpect(content().string(containsString("name=\"desde\"")))
                .andExpect(content().string(not(containsString("Z - A"))))
                .andExpect(content().string(not(containsString("A - Z"))));

        mvc.perform(get("/compras").param("orden", "asc").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Más antiguas")));
    }

    @Test
    void comprasConRangoInvertidoVuelveAlListadoConUnMensaje() throws Exception {
        mvc.perform(get("/compras").param("desde", "2026-11-30").param("hasta", "2026-11-01").with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/compras"))
                .andExpect(flash().attribute("error", containsString("Desde")));
    }

    // ── Clientes ──

    @Test
    void clientesPaginaYConservaLaBusqueda() throws Exception {
        for (int i = 0; i < 12; i++) {
            ClienteEntity c = datos.cliente();
            c.setRazonSocial("Cliente   Paginado " + (char) ('A' + i));
            clienteRepository.save(c);
        }

        mvc.perform(get("/clientes").param("q", "CLIENTE paginado").param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase", "/clientes?q=CLIENTE%20paginado&"))
                .andExpect(content().string(containsString("12 clientes registrados")))
                .andExpect(content().string(containsString("Mostrando 11–12 de 12")));
    }
}
