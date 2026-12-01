package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.EstadoVenta;
import com.example.boticadesarrolloweb.enums.MetodoPago;
import com.example.boticadesarrolloweb.model.Cliente;
import com.example.boticadesarrolloweb.model.DetalleVenta;
import com.example.boticadesarrolloweb.model.PuntoVentaDto;
import com.example.boticadesarrolloweb.model.Venta;
import com.example.boticadesarrolloweb.repository.*;
import com.example.boticadesarrolloweb.util.FechaBotica;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.example.boticadesarrolloweb.exception.ClienteException;
import com.example.boticadesarrolloweb.exception.VentaException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas de integración de Clientes y del módulo Ventas contra la BD de pruebas (botica_test, vacía):
 * cada test crea su usuario, sus clientes y sus productos con DatosPrueba.
 * @Transactional: ROLLBACK al final de cada test.
 */
@SpringBootTest
@Transactional
public class GestionVentaServiceTest {

    @Autowired GestionVentaService gestionVentaService;
    @Autowired PuntoVentaService puntoVentaService;
    @Autowired ClienteService clienteService;
    @Autowired LoteRepository loteRepository;
    @Autowired ProductoRepository productoRepository;
    @Autowired VentaRepository ventaRepository;
    @Autowired EntityManager em;

    @Autowired DatosPrueba datos;

    private UsuarioEntity admin;

    @BeforeEach
    void crearUsuario() {
        admin = datos.administrador();
    }

    private ClienteEntity cliente() {
        return clienteService.guardar(Cliente.builder().ruc(DatosPrueba.rucValido()).razonSocial("Empresa de Prueba S.A.C.").build());
    }

    private Integer idAdmin() {
        return admin.getIdUsuario();
    }

    /** Producto con un lote vigente de 50 unidades (suficiente para todos los tests de esta clase). */
    private ProductoEntity productoConStock() {
        return datos.productoConStock(50);
    }

    private int stock(Integer idProducto) {
        return loteRepository.sumStockVendible(idProducto, FechaBotica.hoy());
    }

    private Venta factura(Integer idCliente, Integer idProducto, int cantidad) {
        return Venta.builder()
                .idCliente(idCliente)
                .metodoPago(MetodoPago.TRANSFERENCIA)
                .detalles(new ArrayList<>(List.of(DetalleVenta.builder().idProducto(idProducto).cantidad(cantidad).build())))
                .build();
    }

    // ── Clientes ──

    @Test
    void clienteConRucRepetidoSeRechaza() {
        ClienteEntity c = cliente();
        var ex = assertThrows(ClienteException.class, () -> clienteService.guardar(
                Cliente.builder().ruc(c.getRuc()).razonSocial("Otra").build()));
        assertTrue(ex.getMessage().contains("Ya existe un cliente"));
    }

    @Test
    void clienteConVentasSeDesactivaEnLugarDeEliminarse() {
        ProductoEntity p = productoConStock();
        ClienteEntity conVentas = cliente();
        gestionVentaService.guardar(factura(conVentas.getIdCliente(), p.getIdProducto(), 1), idAdmin());
        ClienteEntity sinVentas = cliente();
        em.flush();

        assertFalse(clienteService.eliminar(conVentas.getIdCliente()));
        assertEquals(0, clienteService.buscarPorId(conVentas.getIdCliente()).getEstado());
        assertTrue(clienteService.eliminar(sinVentas.getIdCliente()));
    }

    // ── Ventas ──

    @Test
    void registraFacturaConCorrelativoYDescuentaStock() {
        ProductoEntity p = productoConStock();
        ClienteEntity c = cliente();
        int antes = stock(p.getIdProducto());

        VentaEntity f1 = gestionVentaService.guardar(factura(c.getIdCliente(), p.getIdProducto(), 2), idAdmin());
        VentaEntity f2 = gestionVentaService.guardar(factura(c.getIdCliente(), p.getIdProducto(), 1), idAdmin());
        em.flush();

        assertEquals("FACTURA", f1.getTipoComprobante());
        assertTrue(f1.getNumeroComprobante().matches("F001-\\d{8}"));
        assertEquals(Integer.parseInt(f1.getNumeroComprobante().substring(5)) + 1,
                Integer.parseInt(f2.getNumeroComprobante().substring(5)), "Correlativo consecutivo");
        assertEquals(c.getIdCliente(), f1.getCliente().getIdCliente());
        assertEquals(0, p.getPrecioVenta().multiply(BigDecimal.valueOf(2)).compareTo(f1.getTotal()));
        assertEquals(antes - 3, stock(p.getIdProducto()));
    }

    @Test
    void facturaSinClienteSeRechaza() {
        ProductoEntity p = productoConStock();
        var ex = assertThrows(VentaException.class,
                () -> gestionVentaService.guardar(factura(null, p.getIdProducto(), 1), idAdmin()));
        assertTrue(ex.getMessage().contains("cliente"));
    }

    @Test
    void editarAjustaStockYConservaElPrecioOriginal() {
        ProductoEntity p = productoConStock();
        BigDecimal precioOriginal = p.getPrecioVenta(); // p y producto son la misma instancia: guardar el valor antes de subirlo
        ClienteEntity c = cliente();
        int antes = stock(p.getIdProducto());
        VentaEntity venta = gestionVentaService.guardar(factura(c.getIdCliente(), p.getIdProducto(), 2), idAdmin());
        em.flush();

        // El precio del producto sube después de la venta
        var producto = productoRepository.findById(p.getIdProducto()).orElseThrow();
        producto.setPrecioVenta(precioOriginal.add(new BigDecimal("10.00")));
        em.flush();
        em.clear();

        Venta edicion = gestionVentaService.cargarParaEditar(venta.getIdVenta());
        assertEquals(1, edicion.getDetalles().size());
        assertEquals(2, edicion.getDetalles().get(0).getCantidad());
        assertEquals(antes, edicion.getDetalles().get(0).getStockDisponible(), "Disponible incluye lo de esta venta");

        edicion.getDetalles().get(0).setCantidad(4);
        edicion.setMetodoPago(MetodoPago.YAPE);
        VentaEntity editada = gestionVentaService.guardar(edicion, idAdmin());
        em.flush();

        assertEquals(antes - 4, stock(p.getIdProducto()));
        assertEquals(0, precioOriginal.multiply(BigDecimal.valueOf(4)).compareTo(editada.getTotal()), "Precio original");
        assertEquals(MetodoPago.YAPE, editada.getMetodoPago());
        assertEquals(venta.getNumeroComprobante(), editada.getNumeroComprobante(), "El número no cambia al editar");
    }

    @Test
    void anularDevuelveElStock() {
        ProductoEntity p = productoConStock();
        int antes = stock(p.getIdProducto());
        VentaEntity venta = gestionVentaService.guardar(factura(cliente().getIdCliente(), p.getIdProducto(), 2), idAdmin());
        em.flush();
        assertEquals(antes - 2, stock(p.getIdProducto()));

        gestionVentaService.anular(venta.getIdVenta());
        em.flush();
        assertEquals(antes, stock(p.getIdProducto()));
        assertEquals(EstadoVenta.ANULADA, ventaRepository.findById(venta.getIdVenta()).orElseThrow().getEstado());
        assertThrows(VentaException.class, () -> gestionVentaService.cargarParaEditar(venta.getIdVenta()));
    }

    @Test
    void boletaDelPuntoDeVentaSeEditaSinCliente() {
        ProductoEntity p = productoConStock();
        var r = puntoVentaService.registrarVenta(new PuntoVentaDto.VentaRequest(MetodoPago.EFECTIVO,
                List.of(new PuntoVentaDto.ItemVenta(p.getIdProducto(), 1))), idAdmin());
        em.flush();
        em.clear();

        Venta edicion = gestionVentaService.cargarParaEditar(r.idVenta());
        assertEquals("BOLETA", edicion.getTipoComprobante());
        assertNull(edicion.getIdCliente());
        edicion.getDetalles().get(0).setCantidad(2);
        VentaEntity editada = gestionVentaService.guardar(edicion, idAdmin());
        assertNull(editada.getCliente());
        assertEquals(0, p.getPrecioVenta().multiply(BigDecimal.valueOf(2)).compareTo(editada.getTotal()));
    }

    @Test
    void ventaAntiguaSinProductosConservaSuTotalAlEditarLaCabecera() {
        VentaEntity antigua = ventaRepository.save(VentaEntity.builder()
                .usuario(admin).tipoComprobante("BOLETA").numeroComprobante("B999-TEST")
                .metodoPago(MetodoPago.EFECTIVO).total(new BigDecimal("45.50")).build());
        em.flush();
        em.clear();

        assertTrue(gestionVentaService.esVentaSinProductos(antigua.getIdVenta()));
        Venta edicion = gestionVentaService.cargarParaEditar(antigua.getIdVenta());
        assertTrue(edicion.getDetalles().isEmpty());
        edicion.setMetodoPago(MetodoPago.PLIN);

        VentaEntity editada = gestionVentaService.guardar(edicion, idAdmin());
        assertEquals(0, new BigDecimal("45.50").compareTo(editada.getTotal()), "Conserva su total");
        assertEquals(MetodoPago.PLIN, editada.getMetodoPago());
    }

    @Test
    void listadoIncluyeBoletasYFacturas() {
        ProductoEntity p = productoConStock();
        ClienteEntity c = cliente();
        VentaEntity f = gestionVentaService.guardar(factura(c.getIdCliente(), p.getIdProducto(), 1), idAdmin());
        puntoVentaService.registrarVenta(new PuntoVentaDto.VentaRequest(MetodoPago.EFECTIVO,
                List.of(new PuntoVentaDto.ItemVenta(p.getIdProducto(), 1))), idAdmin());
        em.flush();

        List<VentaEntity> porRuc = gestionVentaService.listar(c.getRuc(), null, null, "desc", 1).getContent();
        assertEquals(1, porRuc.size());
        assertEquals(f.getIdVenta(), porRuc.get(0).getIdVenta());
        assertTrue(gestionVentaService.listar(null, null, null, "desc", 1).getContent().stream()
                        .anyMatch(v -> v.getCliente() == null),
                "Las boletas del Punto de Venta (sin cliente) también aparecen");
    }
}
