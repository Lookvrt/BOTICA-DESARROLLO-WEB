package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.DetalleVentaEntity;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.MetodoPago;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.ItemVenta;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.VentaRequest;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.VentaResponse;
import com.example.boticadesarrolloweb.repository.DetalleVentaRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.VentaRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.example.boticadesarrolloweb.exception.VentaException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Prueba de integración contra la BD de pruebas (botica_test, vacía): cada test crea su producto y sus lotes
 * con DatosPrueba. @Transactional hace ROLLBACK al final de cada test.
 */
@SpringBootTest
@Transactional
class PuntoVentaServiceTest {

    @Autowired PuntoVentaService puntoVentaService;
    @Autowired LoteRepository loteRepository;
    @Autowired VentaRepository ventaRepository;
    @Autowired DetalleVentaRepository detalleVentaRepository;
    @Autowired DatosPrueba datos;
    @Autowired EntityManager em;

    private Integer idAdmin;

    @BeforeEach
    void crearUsuario() {
        idAdmin = datos.administrador().getIdUsuario();
    }

    @Test
    void registraVentaYDescuentaStockFefo() {
        // Dos lotes vigentes: el que vence antes (1 unidad) debe agotarse primero, luego el siguiente
        LocalDate hoy = FechaBotica.hoy();
        ProductoEntity p = datos.producto(1);
        LoteEntity primero = datos.lote(p, "FEFO-A", hoy.plusMonths(6), 1);
        LoteEntity segundo = datos.lote(p, "FEFO-B", hoy.plusYears(1), 5);
        int stockAntes = loteRepository.sumStockVendible(p.getIdProducto(), hoy);
        assertEquals(6, stockAntes);

        VentaResponse r = puntoVentaService.registrarVenta(
                new VentaRequest(MetodoPago.YAPE, List.of(new ItemVenta(p.getIdProducto(), 2))), idAdmin);
        em.flush();
        em.clear();

        assertEquals(0, p.getPrecioVenta().multiply(BigDecimal.valueOf(2)).compareTo(r.total()));
        assertTrue(r.numeroComprobante().startsWith("B001-"));
        assertEquals(stockAntes - 2, loteRepository.sumStockVendible(p.getIdProducto(), hoy));

        VentaEntity venta = ventaRepository.findById(r.idVenta()).orElseThrow();
        assertEquals(MetodoPago.YAPE, venta.getMetodoPago());
        assertEquals(0, r.total().compareTo(venta.getTotal()));
        assertNotNull(venta.getFechaVenta(), "fecha_venta debe quedar asignada al registrar la venta");

        List<DetalleVentaEntity> detalles = detalleVentaRepository.findByVentaConLote(r.idVenta());
        assertEquals(2, detalles.stream().mapToInt(DetalleVentaEntity::getCantidad).sum());

        // FEFO: el lote que vence antes quedó en 0 y el siguiente cedió solo 1 unidad
        assertEquals(0, loteRepository.findById(primero.getIdLote()).orElseThrow().getStockActual());
        assertEquals(4, loteRepository.findById(segundo.getIdLote()).orElseThrow().getStockActual());
    }

    @Test
    void noVendeUnidadesDeLotesVencidos() {
        // 30 unidades vencidas + 2 vigentes: solo las 2 vigentes se pueden vender
        ProductoEntity p = datos.productoConLotes("V", 5, 30, 2);

        var ex = assertThrows(VentaException.class, () -> puntoVentaService.registrarVenta(
                new VentaRequest(MetodoPago.EFECTIVO, List.of(new ItemVenta(p.getIdProducto(), 3))), idAdmin));
        assertTrue(ex.getMessage().contains("Stock insuficiente"));
    }

    @Test
    void rechazaVentaSiNoHayStockSuficiente() {
        ProductoEntity p = datos.productoConStock(4);
        var ex = assertThrows(VentaException.class, () ->
                puntoVentaService.registrarVenta(
                        new VentaRequest(MetodoPago.EFECTIVO, List.of(new ItemVenta(p.getIdProducto(), 5))),
                        idAdmin));
        assertTrue(ex.getMessage().contains("Stock insuficiente"));
    }

    @Test
    void elBuscadorMuestraSoloElStockVendible() {
        ProductoEntity p = datos.productoConLotes("B", 5, 30, 2);

        var resultado = puntoVentaService.buscarProductos(p.getCodigo()).stream()
                .filter(r -> r.idProducto().equals(p.getIdProducto())).findFirst().orElseThrow();

        assertEquals(2, resultado.stock());
    }

    @Test
    void rechazaCarritoVacio() {
        assertThrows(VentaException.class, () ->
                puntoVentaService.registrarVenta(new VentaRequest(MetodoPago.EFECTIVO, List.of()), idAdmin));
    }
}
