package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * El inventario pagina en BD. Estas pruebas aseguran que la regla de estado de stock escrita en la consulta
 * coincide con la de InventarioItemDto.from (la que usa el resto del sistema) y que las páginas son completas.
 */
@SpringBootTest
@Transactional
class InventarioPaginadoTest {

    @Autowired ProductoService productoService;
    @Autowired DatosPrueba datos;

    private static Set<Integer> ids(Collection<InventarioItemDto> items) {
        return items.stream().map(i -> i.getProducto().getIdProducto()).collect(Collectors.toSet());
    }

    @Test
    void elFiltroDeStockEnBdCoincideConLaClasificacionDelDto() {
        String pref = "INV" + DatosPrueba.sufijo();
        ProductoEntity agotadoSinLotes = datos.productoConLotes(pref + "-A", 5, 0, 0);
        ProductoEntity agotadoSoloVencido = datos.productoConLotes(pref + "-B", 5, 50, 0);
        ProductoEntity criticoEnElLimite = datos.productoConLotes(pref + "-C", 5, 0, 5);    // vendible == mínimo
        ProductoEntity criticoConVencidas = datos.productoConLotes(pref + "-D", 5, 40, 3);  // las vencidas no cuentan
        ProductoEntity normalEnElLimite = datos.productoConLotes(pref + "-E", 5, 0, 6);     // vendible == mínimo + 1
        ProductoEntity normal = datos.productoConLotes(pref + "-F", 5, 0, 100);

        for (String filtro : List.of("TODOS", "NORMAL", "CRITICO", "AGOTADO")) {
            assertEquals(ids(productoService.listarInventario(pref, null, filtro)),
                    ids(productoService.paginarInventario(pref, null, filtro, 1).getContent()),
                    "La BD y el DTO deben clasificar igual con el filtro " + filtro);
        }
        assertEquals(Set.of(agotadoSinLotes.getIdProducto(), agotadoSoloVencido.getIdProducto()),
                ids(productoService.paginarInventario(pref, null, "AGOTADO", 1).getContent()));
        assertEquals(Set.of(criticoEnElLimite.getIdProducto(), criticoConVencidas.getIdProducto()),
                ids(productoService.paginarInventario(pref, null, "CRITICO", 1).getContent()));
        assertEquals(Set.of(normalEnElLimite.getIdProducto(), normal.getIdProducto()),
                ids(productoService.paginarInventario(pref, null, "NORMAL", 1).getContent()));
        assertEquals(6, productoService.paginarInventario(pref, null, "TODOS", 1).getTotalElements());
    }

    @Test
    void unFiltroDesconocidoNoFiltra() {
        String pref = "INV" + DatosPrueba.sufijo();
        datos.productoConLotes(pref + "-A", 5, 0, 0);
        datos.productoConLotes(pref + "-B", 5, 0, 100);

        assertEquals(2, productoService.paginarInventario(pref, null, "LOQUESEA", 1).getTotalElements());
        assertEquals(2, productoService.paginarInventario(pref, null, null, 1).getTotalElements());
        assertEquals(2, productoService.paginarInventario(pref, null, "  ", 1).getTotalElements());
    }

    @Test
    void lasTarjetasDeResumenCoincidenConElCalculoEnMemoria() {
        String pref = "INV" + DatosPrueba.sufijo();
        datos.productoConLotes(pref + "-A", 5, 0, 0);       // agotado
        datos.productoConLotes(pref + "-B", 5, 30, 0);      // agotado (solo vencido)
        datos.productoConLotes(pref + "-C", 5, 0, 4);       // crítico
        datos.productoConLotes(pref + "-D", 5, 0, 50);      // normal
        // Por vencer: el límite es DIAS_POR_VENCER inclusive
        ProductoEntity justoEnElLimite = datos.producto(5);
        datos.lote(justoEnElLimite, "PV", FechaBotica.hoy().plusDays(InventarioItemDto.DIAS_POR_VENCER), 10);
        ProductoEntity pasadoDelLimite = datos.producto(5);
        datos.lote(pasadoDelLimite, "NV", FechaBotica.hoy().plusDays(InventarioItemDto.DIAS_POR_VENCER + 1), 10);
        ProductoEntity venceHoy = datos.producto(5);
        datos.lote(venceHoy, "HOY", FechaBotica.hoy(), 10);
        ProductoEntity vencioAyerSinStockVigente = datos.producto(5);
        datos.lote(vencioAyerSinStockVigente, "AYER", FechaBotica.hoy().minusDays(1), 10);

        List<InventarioItemDto> todos = productoService.listarInventario(null, null, null);
        ProductoService.ResumenInventario r = productoService.resumenInventario();

        assertEquals(todos.size(), r.total());
        assertEquals(todos.stream().filter(i -> "NORMAL".equals(i.getEstadoStock())).count(), r.enStock());
        assertEquals(todos.stream().filter(i -> "CRITICO".equals(i.getEstadoStock())).count(), r.criticos());
        assertEquals(todos.stream().filter(i -> "AGOTADO".equals(i.getEstadoStock())).count(), r.agotados());
        assertEquals(todos.stream().filter(InventarioItemDto::isProximoAVencer).count(), r.porVencer());
        assertEquals(2, r.porVencer(), "Solo el del límite exacto (45 días) y el que vence hoy");
        assertEquals(r.total(), r.enStock() + r.criticos() + r.agotados());
    }

    @Test
    void laPaginacionDevuelvePaginasCompletasSinRepetirNiSaltarFilas() {
        List<ProductoEntity> creados = new ArrayList<>();
        for (int i = 0; i < 23; i++) {
            creados.add(datos.producto(5));
        }

        Page<InventarioItemDto> p1 = productoService.paginarInventario("producto de prueba", null, null, 1);
        Page<InventarioItemDto> p2 = productoService.paginarInventario("producto de prueba", null, null, 2);
        Page<InventarioItemDto> p3 = productoService.paginarInventario("producto de prueba", null, null, 3);

        assertEquals(23, p1.getTotalElements());
        assertEquals(3, p1.getTotalPages());
        assertEquals(10, p1.getNumberOfElements());
        assertEquals(10, p2.getNumberOfElements());
        assertEquals(3, p3.getNumberOfElements());

        List<Integer> todos = new ArrayList<>();
        for (Page<InventarioItemDto> p : List.of(p1, p2, p3)) {
            p.getContent().forEach(i -> todos.add(i.getProducto().getIdProducto()));
        }
        assertEquals(23, Set.copyOf(todos).size(), "Sin repetidos entre páginas");
        List<Integer> ordenados = new ArrayList<>(todos);
        ordenados.sort(java.util.Comparator.reverseOrder());
        assertEquals(ordenados, todos, "Más recientes primero (id descendente) a lo largo de todas las páginas");
    }

    @Test
    void unaPaginaFueraDeRangoMuestraLaUltimaYUnaInvalidaLaPrimera() {
        for (int i = 0; i < 12; i++) {
            datos.producto(5);
        }
        assertEquals(1, productoService.paginarInventario("producto de prueba", null, null, 99).getNumber(),
                "99 -> última página (la 2, índice 1)");
        assertEquals(2, productoService.paginarInventario("producto de prueba", null, null, 99).getNumberOfElements());
        assertEquals(0, productoService.paginarInventario("producto de prueba", null, null, -4).getNumber());
        assertEquals(0, productoService.paginarInventario("producto de prueba", null, null, null).getNumber());
    }

    @Test
    void cadaPaginaCargaLosLotesDeSusProductos() {
        ProductoEntity p = datos.productoConLotes("LOTES", 5, 4, 6);

        InventarioItemDto item = productoService.paginarInventario("LOTES", null, null, 1).getContent().stream()
                .filter(i -> i.getProducto().getIdProducto().equals(p.getIdProducto())).findFirst().orElseThrow();

        assertEquals(2, item.getCantidadLotes());
        assertEquals(6, item.getStockVendible());
        assertEquals(4, item.getUnidadesVencidas());
    }

    @Test
    void elFiltroDeCategoriaSeCombinaConElDeStock() {
        ProductoEntity a = datos.productoConLotes("CAT-A", 5, 0, 0);
        datos.productoConLotes("CAT-B", 5, 0, 0);
        Integer idCategoria = a.getCategoria().getIdCategoria();

        Page<InventarioItemDto> r = productoService.paginarInventario(null, idCategoria, "AGOTADO", 1);

        assertEquals(Set.of(a.getIdProducto()), ids(r.getContent()));
    }
}