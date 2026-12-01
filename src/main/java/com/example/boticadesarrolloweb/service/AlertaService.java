package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.util.Busqueda;
import com.example.boticadesarrolloweb.util.FechaBotica;
import com.example.boticadesarrolloweb.util.Paginacion;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Alertas de stock mínimo: productos activos cuyo stock VENDIBLE (lotes no vencidos) es menor al mínimo
 * configurado. Todo se resuelve en BD (filtro, búsqueda, orden y paginación), ordenado por el faltante más grande
 * primero (el id más reciente desempata).
 */
@Service
@RequiredArgsConstructor
public class AlertaService {

    /** Niveles de alerta aceptados (cualquier otro valor, o null, significa «todas»). */
    public static final String NIVEL_AGOTADOS = "AGOTADOS";
    public static final String NIVEL_CRITICOS = "CRITICOS";

    private final ProductoRepository productoRepository;
    private final ProductoService productoService;

    /** Todas las alertas, sin paginar ni filtrar (las usa Compras para sugerir cantidades). */
    @Transactional(readOnly = true)
    public List<InventarioItemDto> listarProductosBajoStockMinimo() {
        return listar(null, null);
    }

    /** Una página de alertas filtradas por la búsqueda (código, nombre o principio activo). */
    @Transactional(readOnly = true)
    public Page<InventarioItemDto> paginar(String query, Integer pagina) {
        String patron = Busqueda.patron(query);
        LocalDate hoy = FechaBotica.hoy();
        Page<ProductoEntity> productos = Paginacion.consultar(pagina,
                pageable -> productoRepository.buscarAlertas(patron, null, hoy, pageable));
        return new PageImpl<>(productoService.construirItems(productos.getContent()),
                productos.getPageable(), productos.getTotalElements());
    }

    /** Todas las alertas que cumplen el filtro (sin paginar): para exportar. */
    @Transactional(readOnly = true)
    public List<InventarioItemDto> listar(String query, String nivel) {
        return productoService.construirItems(
                productoRepository.listarAlertas(Busqueda.patron(query), normalizarNivel(nivel), FechaBotica.hoy()));
    }

    /** Ids de todas las alertas que cumplen el filtro, en el orden de la tabla: para «Comprar todo». */
    @Transactional(readOnly = true)
    public List<Integer> listarIds(String query, String nivel) {
        return productoRepository.idsAlertas(Busqueda.patron(query), normalizarNivel(nivel), FechaBotica.hoy());
    }

    @Transactional(readOnly = true)
    public long contar(String query, String nivel) {
        return productoRepository.contarAlertas(Busqueda.patron(query), normalizarNivel(nivel), FechaBotica.hoy());
    }

    /** «AGOTADOS» o «CRITICOS» (sin importar mayúsculas); todo lo demás es «todas» (null). */
    public static String normalizarNivel(String nivel) {
        if (nivel == null || nivel.isBlank()) {
            return null;
        }
        String n = nivel.trim().toUpperCase(Locale.ROOT);
        return NIVEL_AGOTADOS.equals(n) || NIVEL_CRITICOS.equals(n) ? n : null;
    }
}