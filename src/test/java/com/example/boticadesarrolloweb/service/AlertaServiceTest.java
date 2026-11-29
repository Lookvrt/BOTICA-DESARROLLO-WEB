package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.repository.CategoriaRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** @Transactional: los productos y lotes de prueba se revierten al terminar cada test. */
@SpringBootTest
@Transactional
class AlertaServiceTest {

    @Autowired AlertaService alertaService;
    @Autowired ProductoRepository productoRepository;
    @Autowired LoteRepository loteRepository;
    @Autowired CategoriaRepository categoriaRepository;

    private ProductoEntity producto(String sufijo, int minimo, int vencidas, int vigentes) {
        return InventarioFixtures.productoConLotes(productoRepository, loteRepository, categoriaRepository,
                sufijo, minimo, vencidas, vigentes);
    }

    @Test
    void ordenaPorFaltanteDeStockVendibleYNoPorStockTotal() {
        // A: 100 unidades vencidas + 2 vigentes -> total 102, vendible 2, faltante 8
        // B: 5 vigentes -> total 5, vendible 5, faltante 5
        // Por stock total A saldría después de B (10 - 102 < 10 - 5); por stock vendible va primero.
        ProductoEntity a = producto("A", 10, 100, 2);
        ProductoEntity b = producto("B", 10, 0, 5);

        List<Integer> ids = alertaService.listarProductosBajoStockMinimo().stream()
                .map(i -> i.getProducto().getIdProducto()).toList();

        assertTrue(ids.contains(a.getIdProducto()), "A debe estar en alerta");
        assertTrue(ids.contains(b.getIdProducto()), "B debe estar en alerta");
        assertTrue(ids.indexOf(a.getIdProducto()) < ids.indexOf(b.getIdProducto()),
                "A (faltante 8 vendible) debe ir antes que B (faltante 5)");
    }

    @Test
    void laListaQuedaOrdenadaDeMayorAMenorFaltanteVendible() {
        producto("C", 10, 50, 1);
        producto("D", 20, 0, 12);
        producto("E", 7, 30, 0);

        List<InventarioItemDto> lista = alertaService.listarProductosBajoStockMinimo();

        for (int i = 0; i < lista.size() - 1; i++) {
            assertTrue(faltante(lista.get(i)) >= faltante(lista.get(i + 1)),
                    "El faltante vendible debe ser no creciente en la posición " + i);
        }
    }

    @Test
    void productoConTodoElStockVencidoApareceEnAlertas() {
        ProductoEntity p = producto("F", 10, 40, 0);

        assertTrue(alertaService.listarProductosBajoStockMinimo().stream()
                .anyMatch(i -> i.getProducto().getIdProducto().equals(p.getIdProducto())));
    }

    private int faltante(InventarioItemDto i) {
        Integer min = i.getProducto().getStockMinimo();
        return (min != null ? min : 0) - i.getStockVendible();
    }
}
