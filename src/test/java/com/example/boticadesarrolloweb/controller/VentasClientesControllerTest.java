package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.model.Cliente;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.repository.ClienteRepository;
import com.example.boticadesarrolloweb.repository.VentaRepository;
import com.example.boticadesarrolloweb.service.ClienteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.http.MediaType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Flujo HTTP real de Clientes y Ventas (formularios, binding, CSRF, vistas).
 * Se autentica con spring-security-test (user(...)) como un administrador creado con DatosPrueba (la BD de
 * pruebas arranca vacía) y hace ROLLBACK de todo al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VentasClientesControllerTest {

    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");

    @Autowired MockMvc mvc;
    @Autowired ClienteService clienteService;
    @Autowired ClienteRepository clienteRepository;
    @Autowired VentaRepository ventaRepository;
    @Autowired DatosPrueba datos;

    /** El administrador de prueba autenticado como ADMINISTRADOR (el nombre coincide con el usuario de la BD). */
    private RequestPostProcessor ADMIN;
    private MockHttpSession session;
    private String csrf;

    @BeforeEach
    void abrirSesion() throws Exception {
        UsuarioEntity admin = datos.administrador();
        ADMIN = user(admin.getUsuario()).roles("ADMINISTRADOR");
        session = new MockHttpSession();
        String html = mvc.perform(get("/ventas").session(session).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Gestión de Ventas")))
                .andReturn().getResponse().getContentAsString();
        Matcher m = CSRF.matcher(html);
        assertTrue(m.find());
        csrf = m.group(1);
    }

    @Test
    void registraClienteConRucValido() throws Exception {
        String ruc = DatosPrueba.rucValido();
        mvc.perform(post("/clientes/guardar").session(session).with(ADMIN).param("_csrf", csrf)
                        .param("ruc", ruc).param("razonSocial", "Clínica de Prueba S.A.C.").param("estado", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/clientes"));
        assertTrue(clienteRepository.findByRuc(ruc).isPresent());
    }

    @Test
    void rechazaClienteConRucInvalido() throws Exception {
        mvc.perform(post("/clientes/guardar").session(session).with(ADMIN).param("_csrf", csrf)
                        .param("ruc", "20100070971").param("razonSocial", "Empresa X").param("estado", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("clientes"))
                .andExpect(model().attributeHasFieldErrors("cliente", "ruc"))
                .andExpect(model().attribute("modalAbrir", "nuevo"));
        assertTrue(clienteRepository.findByRuc("20100070971").isEmpty());
    }

    @Test
    void registraFacturaDesdeElFormularioYLuegoAbreSuEdicion() throws Exception {
        ProductoEntity p = datos.productoConStock(20);
        ClienteEntity c = clienteService.guardar(Cliente.builder().ruc(DatosPrueba.rucValido()).razonSocial("Cliente Factura SAC").build());

        mvc.perform(post("/ventas/guardar").session(session).with(ADMIN).param("_csrf", csrf)
                        .param("idCliente", c.getIdCliente().toString())
                        .param("metodoPago", "TRANSFERENCIA")
                        .param("detalles[0].idProducto", p.getIdProducto().toString())
                        .param("detalles[0].cantidad", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("mensaje", containsString("Factura F001-")));

        Integer idVenta = ventaRepository.findAll().stream()
                .filter(v -> v.getCliente() != null && v.getCliente().getIdCliente().equals(c.getIdCliente()))
                .map(v -> v.getIdVenta()).findFirst().orElseThrow();

        String html = mvc.perform(get("/ventas/editar/" + idVenta).session(session).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(model().attribute("modalAbrir", "editar"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Editar Venta F001-"));
        assertTrue(html.contains("Actualizar Venta"));
        assertTrue(html.contains(p.getNombre()));

        // El listado muestra la factura con su cliente
        mvc.perform(get("/ventas").param("q", c.getRuc()).session(session).with(ADMIN))
                .andExpect(content().string(containsString("Cliente Factura SAC")));
    }

    @Test
    void facturaSinClienteVuelveAlModalConElError() throws Exception {
        ProductoEntity p = datos.productoConStock(20);
        mvc.perform(post("/ventas/guardar").session(session).with(ADMIN).param("_csrf", csrf)
                        .param("metodoPago", "EFECTIVO")
                        .param("detalles[0].idProducto", p.getIdProducto().toString())
                        .param("detalles[0].cantidad", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("ventas"))
                .andExpect(model().attribute("modalAbrir", "nuevo"))
                .andExpect(model().attribute("error", containsString("cliente")))
                .andExpect(content().string(containsString(p.getNombre())));
    }

    // ── Errores de negocio resueltos por el GlobalExceptionHandler (sin try/catch en el controlador) ──

    @Test
    void anularVentaInexistenteVuelveALaListaConElMensaje() throws Exception {
        mvc.perform(post("/ventas/anular/999999").session(session).with(ADMIN).param("_csrf", csrf))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ventas"))
                .andExpect(flash().attribute("error", "La venta no existe."));
    }

    @Test
    void editarVentaInexistenteVuelveALaLista() throws Exception {
        mvc.perform(get("/ventas/editar/999999").session(session).with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ventas"))
                .andExpect(flash().attribute("error", "La venta no existe."));
    }

    @Test
    void registrarVentaConCarritoVacioResponde400ConJson() throws Exception {
        mvc.perform(post("/punto-de-venta/api/registrar").session(session).with(ADMIN).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("El carrito está vacío.")));
    }

    @Test
    void paginaDeClientesCarga() throws Exception {
        mvc.perform(get("/clientes").session(session).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Gestión de Clientes")));
    }
}
