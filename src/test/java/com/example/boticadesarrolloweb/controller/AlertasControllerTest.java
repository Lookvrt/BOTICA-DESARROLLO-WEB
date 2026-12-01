package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pantalla de Alertas (búsqueda y paginación en el servidor), exportación PDF/Excel y «Comprar todo». */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertasControllerTest {

    private static final RequestPostProcessor ADMIN = user("admin-prueba").roles("ADMINISTRADOR");

    @Autowired MockMvc mvc;
    @Autowired DatosPrueba datos;

    private static String inicio(byte[] bytes, int n) {
        return new String(bytes, 0, n, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    @Test
    void laBusquedaYLaPaginacionSeHacenEnElServidorYConservanLaBusqueda() throws Exception {
        String pref = "AL" + DatosPrueba.sufijo();
        for (int i = 0; i < 12; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, 0);
        }
        datos.productoConLotes("OTRO" + DatosPrueba.sufijo(), 5, 0, 0);

        mvc.perform(get("/alertas").param("q", pref).param("pagina", "2").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("paginaBase", "/alertas?q=" + pref + "&"))
                .andExpect(model().attribute("totalAlertas", 12L))
                .andExpect(content().string(containsString("12 productos en alerta")))
                .andExpect(content().string(containsString("Mostrando 11–12 de 12")))
                .andExpect(content().string(containsString("pagina=1")))
                .andExpect(content().string(containsString("todasAlertas=true")))
                .andExpect(content().string(containsString("alertaQ=" + pref)))
                .andExpect(content().string(not(containsString("fila-alerta"))));
    }

    @Test
    void sinCoincidenciasSeMuestraElMensajeDeBusquedaPeroLaExportacionSigueHabilitada() throws Exception {
        datos.productoConLotes("ALX" + DatosPrueba.sufijo(), 5, 0, 0);

        mvc.perform(get("/alertas").param("q", "noexistenada").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ningún producto coincide con la búsqueda.")))
                .andExpect(model().attribute("hayAlertas", true));
    }

    @Test
    void sinAlertasSeMuestraElMensajeVacioYSeDeshabilitaLaExportacion() throws Exception {
        mvc.perform(get("/alertas").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("hayAlertas", false))
                .andExpect(content().string(containsString("Todos los productos están por encima de su stock mínimo.")));
    }

    @Test
    void exportaExcelConLasColumnasElegidas() throws Exception {
        datos.productoConLotes("EXPC", 5, 0, 0);

        MvcResult r = mvc.perform(get("/alertas/exportar/excel").param("nivel", "AGOTADOS")
                        .param("cols", "codigo").param("cols", "stock").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("alertas-stock-minimo-")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".xlsx")))
                .andReturn();

        assertEquals("PK", inicio(r.getResponse().getContentAsByteArray(), 2), "Un .xlsx es un zip");
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                r.getResponse().getContentType());
    }

    @Test
    void exportaPdf() throws Exception {
        datos.productoConLotes("EXPP", 5, 0, 2);

        MvcResult r = mvc.perform(get("/alertas/exportar/pdf").param("nivel", "CRITICOS")
                        .param("cols", "codigo,nombre,faltante").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".pdf")))
                .andReturn();

        assertEquals("%PDF", inicio(r.getResponse().getContentAsByteArray(), 4));
        assertEquals(MediaType.APPLICATION_PDF_VALUE, r.getResponse().getContentType());
    }

    @Test
    void sinColumnasVuelveAAlertasConUnMensaje() throws Exception {
        datos.productoConLotes("EXPN", 5, 0, 0);

        mvc.perform(get("/alertas/exportar/excel").param("nivel", "TODAS").with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/alertas"))
                .andExpect(flash().attribute("error", containsString("al menos una columna")));
    }

    @Test
    void sinAlertasParaExportarVuelveAAlertasConUnMensaje() throws Exception {
        mvc.perform(get("/alertas/exportar/pdf").param("cols", "codigo").with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/alertas"))
                .andExpect(flash().attribute("error", containsString("No hay productos en alerta")));
    }

    @Test
    void comprarTodoLlevaLasAlertasQueCoincidenConLaBusquedaNoSoloLaPagina() throws Exception {
        String pref = "ALC" + DatosPrueba.sufijo();
        ProductoEntity a = datos.productoConLotes(pref + "-A", 10, 0, 2);
        ProductoEntity b = datos.productoConLotes(pref + "-B", 10, 0, 1);
        String otraEtiqueta = "AJENO" + DatosPrueba.sufijo();
        datos.productoConLotes(otraEtiqueta, 10, 0, 0);

        mvc.perform(get("/compras").param("todasAlertas", "true").param("alertaQ", pref).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("modalAbrir", "nuevo"))
                .andExpect(content().string(containsString(a.getNombre())))
                .andExpect(content().string(containsString(b.getNombre())))
                .andExpect(content().string(not(containsString("TEST STOCK VENDIBLE " + otraEtiqueta))));
    }

    @Test
    void comprarTodoSinBusquedaTraeTodasLasAlertas() throws Exception {
        ProductoEntity a = datos.productoConLotes("TODAS-A" + DatosPrueba.sufijo(), 10, 0, 2);
        ProductoEntity b = datos.productoConLotes("TODAS-B" + DatosPrueba.sufijo(), 10, 0, 1);

        mvc.perform(get("/compras").param("todasAlertas", "true").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(a.getNombre())))
                .andExpect(content().string(containsString(b.getNombre())));
    }
}
