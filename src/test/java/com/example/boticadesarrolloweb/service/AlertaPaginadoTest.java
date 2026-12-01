package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Alertas en BD: criterio (vendible < mínimo), niveles, búsqueda, orden por faltante, paginación y ids. */
@SpringBootTest
@Transactional
class AlertaPaginadoTest {

    @Autowired AlertaService alertaService;
    @Autowired ProductoRepository productoRepository;
    @Autowired DatosPrueba datos;

    private static List<Integer> ids(List<InventarioItemDto> items) {
        return items.stream().map(i -> i.getProducto().getIdProducto()).toList();
    }

    @Test
    void soloSeListanLosProductosActivosConStockVendibleBajoElMinimo() {
        String pref = "AL" + DatosPrueba.sufijo();
        ProductoEntity agotado = datos.productoConLotes(pref + "-A", 5, 0, 0);
        ProductoEntity agotadoSoloVencido = datos.productoConLotes(pref + "-B", 5, 50, 0);
        ProductoEntity bajo = datos.productoConLotes(pref + "-C", 5, 0, 3);
        datos.productoConLotes(pref + "-D", 5, 0, 5);      // vendible == mínimo: NO es alerta (criterio estricto)
        datos.productoConLotes(pref + "-E", 5, 0, 6);      // por encima del mínimo
        datos.productoConLotes(pref + "-F", 0, 0, 0);      // mínimo 0: nunca está bajo
        ProductoEntity inactivo = datos.productoConLotes(pref + "-G", 5, 0, 0);
        inactivo.setEstado(0);
        productoRepository.save(inactivo);

        Set<Integer> esperados = Set.of(agotado.getIdProducto(), agotadoSoloVencido.getIdProducto(), bajo.getIdProducto());
        assertEquals(esperados, Set.copyOf(ids(alertaService.listar(pref, null))));
        assertEquals(3, alertaService.contar(pref, null));
    }

    @Test
    void elOrdenEsPorMayorFaltanteYElIdMasRecienteDesempata() {
        String pref = "AL" + DatosPrueba.sufijo();
        ProductoEntity a = datos.productoConLotes(pref + "-A", 5, 0, 0);     // faltante 5
        ProductoEntity b = datos.productoConLotes(pref + "-B", 5, 50, 0);    // faltante 5 (las vencidas no cuentan)
        ProductoEntity c = datos.productoConLotes(pref + "-C", 5, 0, 3);     // faltante 2
        ProductoEntity h = datos.productoConLotes(pref + "-H", 10, 0, 0);    // faltante 10

        assertEquals(List.of(h.getIdProducto(), b.getIdProducto(), a.getIdProducto(), c.getIdProducto()),
                ids(alertaService.listar(pref, null)));
        assertEquals(ids(alertaService.listar(pref, null)), alertaService.listarIds(pref, null),
                "«Comprar todo» usa los mismos ids y el mismo orden que la tabla");
    }

    @Test
    void losNivelesSeparanAgotadosDeStockBajo() {
        String pref = "AL" + DatosPrueba.sufijo();
        ProductoEntity a = datos.productoConLotes(pref + "-A", 5, 0, 0);
        ProductoEntity b = datos.productoConLotes(pref + "-B", 5, 50, 0);
        ProductoEntity c = datos.productoConLotes(pref + "-C", 5, 0, 3);

        assertEquals(Set.of(a.getIdProducto(), b.getIdProducto()), Set.copyOf(ids(alertaService.listar(pref, "AGOTADOS"))));
        assertEquals(Set.of(c.getIdProducto()), Set.copyOf(ids(alertaService.listar(pref, "CRITICOS"))));
        assertEquals(Set.of(c.getIdProducto()), Set.copyOf(ids(alertaService.listar(pref, "criticos"))), "Sin distinguir mayúsculas");
        assertEquals(3, alertaService.listar(pref, "TODAS").size());
        assertEquals(3, alertaService.listar(pref, "LOQUESEA").size(), "Un nivel desconocido equivale a «todas»");
        assertEquals(3, alertaService.listar(pref, null).size());
        assertEquals(2, alertaService.contar(pref, "AGOTADOS"));
    }

    @Test
    void laBusquedaIgnoraEspaciosYMayusculasYBuscaEnCodigoNombreYPrincipioActivo() {
        String pref = "AL" + DatosPrueba.sufijo();
        ProductoEntity a = datos.productoConLotes(pref + "-A", 5, 0, 0);
        a.setPrincipioActivo("Paracetamol Forte");
        productoRepository.save(a);
        datos.productoConLotes(pref + "-B", 5, 0, 0);

        assertEquals(List.of(a.getIdProducto()), ids(alertaService.listar("para cetamol", null)), "Por principio activo con espacios");
        assertEquals(List.of(a.getIdProducto()), ids(alertaService.listar("PARACETAMOLFORTE", null)));
        assertEquals(List.of(a.getIdProducto()), ids(alertaService.listar(a.getCodigo().toLowerCase(), null)), "Por código");
        assertEquals(List.of(a.getIdProducto()), ids(alertaService.listar(pref.toLowerCase() + " - a", null)), "Por nombre");
        assertEquals(2, alertaService.listar(pref, null).size());
        assertTrue(alertaService.listar("%", null).isEmpty(), "El % es un carácter literal, no un comodín");
    }

    @Test
    void laPaginacionDevuelvePaginasCompletasSinRepetirNiSaltar() {
        String pref = "AL" + DatosPrueba.sufijo();
        for (int i = 0; i < 23; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, 0);   // mismo faltante: el id desempata
        }
        Page<InventarioItemDto> p1 = alertaService.paginar(pref, 1);
        Page<InventarioItemDto> p2 = alertaService.paginar(pref, 2);
        Page<InventarioItemDto> p3 = alertaService.paginar(pref, 3);

        assertEquals(23, p1.getTotalElements());
        assertEquals(3, p1.getTotalPages());
        assertEquals(10, p1.getNumberOfElements());
        assertEquals(10, p2.getNumberOfElements());
        assertEquals(3, p3.getNumberOfElements());

        List<Integer> todos = new ArrayList<>();
        for (Page<InventarioItemDto> p : List.of(p1, p2, p3)) {
            todos.addAll(ids(p.getContent()));
        }
        assertEquals(23, Set.copyOf(todos).size(), "Sin repetidos entre páginas");
        assertEquals(todos.stream().sorted(Comparator.reverseOrder()).toList(), todos);
        assertEquals(todos, alertaService.listarIds(pref, null));
    }

    @Test
    void unaPaginaFueraDeRangoMuestraLaUltimaYUnaInvalidaLaPrimera() {
        String pref = "AL" + DatosPrueba.sufijo();
        for (int i = 0; i < 12; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, 0);
        }
        assertEquals(1, alertaService.paginar(pref, 99).getNumber());
        assertEquals(2, alertaService.paginar(pref, 99).getNumberOfElements());
        assertEquals(0, alertaService.paginar(pref, -2).getNumber());
        assertEquals(0, alertaService.paginar(pref, null).getNumber());
    }

    @Test
    void laListaCompletaQueUsanComprasYDashboardCoincideConElConteo() {
        String pref = "AL" + DatosPrueba.sufijo();
        for (int i = 0; i < 4; i++) {
            datos.productoConLotes(pref + "-" + i, 5, 0, i);
        }
        assertEquals(alertaService.contar(null, null), alertaService.listarProductosBajoStockMinimo().size());
    }

    @Test
    void cadaItemTraeSusLotesParaCalcularElStockVendible() {
        ProductoEntity p = datos.productoConLotes("ALLOTES" + DatosPrueba.sufijo(), 10, 40, 3);

        InventarioItemDto item = alertaService.listar(p.getCodigo(), null).get(0);

        assertEquals(3, item.getStockVendible());
        assertEquals(2, item.getCantidadLotes());
    }
}
