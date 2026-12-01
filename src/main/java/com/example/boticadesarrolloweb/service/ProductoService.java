package com.example.boticadesarrolloweb.service;

import org.springframework.data.domain.PageImpl;
import java.util.Locale;
import java.time.LocalDate;
import com.example.boticadesarrolloweb.util.FechaBotica;
import com.example.boticadesarrolloweb.util.Paginacion;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final LoteRepository loteRepository;

    @Transactional(readOnly = true)
    public String generarSiguienteCodigo() {
        return String.format("MED%03d", productoRepository.maxNumeroCodigoMed() + 1);
    }

    public List<ProductoEntity> listar(String query, Integer idCategoria) {
        String queryLimpio = (query != null) ? query.trim() : "";
        return productoRepository.buscarPorNombreYCategoria(queryLimpio, idCategoria);
    }

    public List<InventarioItemDto> listarInventario(String query, Integer idCategoria, String filtroStock) {
        List<ProductoEntity> productos = listar(query, idCategoria);

        Map<Integer, List<LoteEntity>> lotesPorProducto = productos.isEmpty() ? Map.of()
                : loteRepository.findByProductoIdProductoInOrderByFechaVencimientoAsc(
                        productos.stream().map(ProductoEntity::getIdProducto).toList())
                .stream()
                .collect(Collectors.groupingBy(l -> l.getProducto().getIdProducto()));

        List<InventarioItemDto> items = productos.stream()
                .map(p -> InventarioItemDto.from(p, lotesPorProducto.getOrDefault(p.getIdProducto(), List.of())))
                .collect(Collectors.toList());

        if (filtroStock != null && !filtroStock.isBlank() && !filtroStock.equalsIgnoreCase("TODOS")) {
            items = items.stream()
                    .filter(i -> i.getEstadoStock().equalsIgnoreCase(filtroStock.trim()))
                    .collect(Collectors.toList());
        }

        return items;
    }

    /** Conteos de las tarjetas de resumen del inventario (todos los productos activos, sin filtros). */
    public record ResumenInventario(long total, long enStock, long criticos, long agotados, long porVencer) {
    }

    /**
     * Una página del inventario. El filtro por estado de stock, la búsqueda y el orden se resuelven en BD para que
     * cada página traiga sus 10 filas completas; los lotes se cargan solo de los productos de la página.
     */
    @Transactional(readOnly = true)
    public Page<InventarioItemDto> paginarInventario(String query, Integer idCategoria, String filtroStock, Integer pagina) {
        String queryLimpio = (query != null) ? query.trim() : "";
        String estado = normalizarEstadoStock(filtroStock);
        LocalDate hoy = FechaBotica.hoy();

        Page<ProductoEntity> productos = Paginacion.consultar(pagina,
                pageable -> productoRepository.buscarInventario(queryLimpio, idCategoria, estado, hoy, pageable));

        return new PageImpl<>(construirItems(productos.getContent()), productos.getPageable(), productos.getTotalElements());
    }

    /** Arma los items de inventario cargando los lotes de TODOS los productos dados con una sola consulta. */
    @Transactional(readOnly = true)
    public List<InventarioItemDto> construirItems(List<ProductoEntity> productos) {
        if (productos.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<LoteEntity>> lotesPorProducto = loteRepository
                .findByProductoIdProductoInOrderByFechaVencimientoAsc(
                        productos.stream().map(ProductoEntity::getIdProducto).toList())
                .stream()
                .collect(Collectors.groupingBy(l -> l.getProducto().getIdProducto()));
        return productos.stream()
                .map(p -> InventarioItemDto.from(p, lotesPorProducto.getOrDefault(p.getIdProducto(), List.of())))
                .toList();
    }

    /** Tarjetas de resumen con consultas COUNT, sin cargar productos ni lotes. */
    @Transactional(readOnly = true)
    public ResumenInventario resumenInventario() {
        LocalDate hoy = FechaBotica.hoy();
        return new ResumenInventario(
                productoRepository.contarPorEstadoStock(null, hoy),
                productoRepository.contarPorEstadoStock("NORMAL", hoy),
                productoRepository.contarPorEstadoStock("CRITICO", hoy),
                productoRepository.contarPorEstadoStock("AGOTADO", hoy),
                productoRepository.contarPorVencer(hoy, hoy.plusDays(InventarioItemDto.DIAS_POR_VENCER)));
    }

    /** «TODOS», vacío o un valor desconocido significan «sin filtro» (null). */
    private static String normalizarEstadoStock(String filtro) {
        if (filtro == null || filtro.isBlank()) {
            return null;
        }
        String estado = filtro.trim().toUpperCase(Locale.ROOT);
        return switch (estado) {
            case "NORMAL", "CRITICO", "AGOTADO" -> estado;
            default -> null;
        };
    }

    public Optional<ProductoEntity> buscarPorId(Integer id) {
        return productoRepository.findById(id);
    }

    public Optional<ProductoEntity> buscarPorCodigo(String codigo) {
        return productoRepository.findByCodigo(codigo.trim().toUpperCase());
    }

    public boolean existeCodigo(String codigo) {
        return productoRepository.contarPorCodigo(codigo.trim().toUpperCase(), 0) > 0;
    }

    /** Lanza NegocioException si otro producto, activo o dado de baja, ya usa el código. */
    @Transactional(readOnly = true)
    public void validarCodigoDisponible(String codigo, Integer idExcluir) {
        if (productoRepository.contarPorCodigo(codigo, idExcluir != null ? idExcluir : 0) > 0) {
            throw new NegocioException("El código " + codigo
                    + " ya está en uso (puede pertenecer a un producto dado de baja).");
        }
    }

    @Transactional
    public ProductoEntity crear(ProductoEntity producto) {
        if (producto.getCodigo() == null || producto.getCodigo().isBlank()) {
            producto.setCodigo(generarSiguienteCodigo());
        } else {
            producto.setCodigo(producto.getCodigo().trim().toUpperCase());
        }
        validarCodigoDisponible(producto.getCodigo(), null);
        if (producto.getEstado() == null) {
            producto.setEstado(1);
        }
        if (producto.getRequiereReceta() == null) {
            producto.setRequiereReceta(0);
        }
        if (producto.getPrecioCompra() == null) {
            producto.setPrecioCompra(BigDecimal.ZERO);
        }

        return productoRepository.save(producto);
    }

    @Transactional
    public ProductoEntity actualizar(ProductoEntity producto) {
        return productoRepository.findById(producto.getIdProducto()).map(actual -> {
            actual.setNombre(producto.getNombre().trim());
            actual.setPrincipioActivo(producto.getPrincipioActivo());
            actual.setConcentracion(producto.getConcentracion());
            actual.setPresentacion(producto.getPresentacion());
            actual.setCategoria(producto.getCategoria());
            actual.setPrecioCompra(producto.getPrecioCompra());
            actual.setPrecioVenta(producto.getPrecioVenta());
            actual.setStockMinimo(producto.getStockMinimo());
            actual.setRequiereReceta(producto.getRequiereReceta() != null ? producto.getRequiereReceta() : 0);
            return productoRepository.save(actual);
        }).orElseThrow(() -> new NegocioException("Producto no encontrado con ID: " + producto.getIdProducto()));
    }

    @Transactional
    public void eliminar(Integer idProducto) {
        productoRepository.deleteById(idProducto);
    }
}