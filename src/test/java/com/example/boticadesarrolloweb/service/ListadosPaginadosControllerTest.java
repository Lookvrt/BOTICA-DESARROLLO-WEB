package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.CompraEntity;
import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.enums.EstadoCompra;
import com.example.boticadesarrolloweb.repository.CompraRepository;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vistas paginadas de Inventario, Proveedores y Usuarios: totales, rango mostrado y enlaces que conservan filtros. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListadosPaginadosControllerTest {

    private static final RequestPostProcessor ADMIN = user("admin-prueba").roles("ADMINISTRADOR");

    @Autowired MockMvc mvc;
    @Autowired DatosPrueba datos;
    @Autowired ProveedorRepository proveedorRepository;
    @Autowired CompraRepository compraRepository;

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
    void proveedoresRegistraEditaEstadoYEliminaInteligentemente() throws Exception {
        String ruc = DatosPrueba.rucValido();
        String nombre = "Proveedor Estado " + DatosPrueba.sufijo();

        // 1. Registrar directamente como Inactivo (estado = 0)
        mvc.perform(post("/proveedores/guardar").with(ADMIN).with(csrf())
                        .param("ruc", ruc)
                        .param("razonSocial", nombre)
                        .param("estado", "0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/proveedores"));

        ProveedorEntity creado = proveedorRepository.findAll().stream()
                .filter(p -> ruc.equals(p.getRuc()))
                .findFirst()
                .orElseThrow();
        assertEquals(0, creado.getEstado());

        // 2. El listado muestra el proveedor inactivo y permite buscarlo por RUC
        mvc.perform(get("/proveedores").param("q", ruc).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(nombre)))
                .andExpect(content().string(containsString("Inactivo")));

        // 3. Al editar, carga el estado actual y permite reactivarlo (estado = 1)
        mvc.perform(get("/proveedores/editar/" + creado.getIdProveedor()).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("modalAbrir", "editar"))
                .andExpect(model().attribute("proveedor", hasProperty("estado", is(0))));

        mvc.perform(post("/proveedores/guardar").with(ADMIN).with(csrf())
                        .param("idProveedor", creado.getIdProveedor().toString())
                        .param("ruc", ruc)
                        .param("razonSocial", nombre)
                        .param("estado", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/proveedores"));
        assertEquals(1, proveedorRepository.findById(creado.getIdProveedor()).orElseThrow().getEstado());

        // 4. Si tiene compras asociadas, eliminar lo desactiva en lugar de borrarlo
        compraRepository.save(CompraEntity.builder()
                .proveedor(creado)
                .usuario(datos.administrador())
                .fechaCompra(FechaBotica.ahora())
                .estado(EstadoCompra.REGISTRADA)
                .build());

        mvc.perform(post("/proveedores/eliminar/" + creado.getIdProveedor()).with(ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/proveedores"))
                .andExpect(flash().attribute("mensaje",
                        "El proveedor tiene compras registradas, así que se desactivó en lugar de eliminarse."));
        assertEquals(0, proveedorRepository.findById(creado.getIdProveedor()).orElseThrow().getEstado());

        // 5. Si no tiene compras asociadas, eliminar lo borra físicamente
        ProveedorEntity sinCompras = datos.proveedor();
        mvc.perform(post("/proveedores/eliminar/" + sinCompras.getIdProveedor()).with(ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/proveedores"))
                .andExpect(flash().attribute("mensaje", "Proveedor eliminado correctamente."));
        assertTrue(proveedorRepository.findById(sinCompras.getIdProveedor()).isEmpty());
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