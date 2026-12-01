package com.example.boticadesarrolloweb.repository;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProductoRepository extends JpaRepository<ProductoEntity, Integer> {

    Optional<ProductoEntity> findByCodigo(String codigo);

    boolean existsByCodigo(String codigo);

    @Query("SELECT p FROM ProductoEntity p LEFT JOIN FETCH p.categoria WHERE p.estado = 1 AND " +
            "(:idCategoria IS NULL OR :idCategoria = 0 OR p.categoria.idCategoria = :idCategoria) AND " +
            "(:query IS NULL OR :query = '' OR LOWER(REPLACE(p.nombre, ' ', '')) LIKE LOWER(CONCAT('%', REPLACE(:query, ' ', ''), '%'))) " +
            "ORDER BY p.idProducto DESC")
    List<ProductoEntity> buscarPorNombreYCategoria(@Param("query") String query,
                                                   @Param("idCategoria") Integer idCategoria);

    // Punto de venta: busca por nombre, código o principio activo
    @Query("SELECT p FROM ProductoEntity p WHERE p.estado = 1 AND (" +
            "LOWER(p.nombre) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
            "LOWER(p.codigo) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
            "LOWER(p.principioActivo) LIKE LOWER(CONCAT('%', :q, '%'))) " +
            "ORDER BY p.nombre ASC")
    List<ProductoEntity> buscarParaVenta(@Param("q") String q, Pageable pageable);

    @Query("SELECT p FROM ProductoEntity p WHERE p.estado = 1 AND " +
            "(LOWER(p.nombre) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
            "LOWER(p.codigo) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
            "LOWER(p.principioActivo) LIKE LOWER(CONCAT('%', :q, '%'))) AND " +
            "EXISTS (SELECT 1 FROM LoteEntity l WHERE l.producto = p AND l.stockActual > 0 AND l.fechaVencimiento >= :hoy) " +
            "ORDER BY p.nombre ASC")
    List<ProductoEntity> buscarVendibles(@Param("q") String q, @Param("hoy") LocalDate hoy, Pageable pageable);

    @Query("SELECT p FROM ProductoEntity p LEFT JOIN FETCH p.categoria WHERE p.estado = 1 ORDER BY p.idProducto DESC")
    List<ProductoEntity> findAllConCategoria();

    /** Mayor número entre los códigos MED### (SQL nativo: incluye productos dados de baja, cuyo código sigue ocupado). */
    @Query(value = "SELECT COALESCE(MAX(CAST(SUBSTRING(codigo, 4) AS UNSIGNED)), 0) FROM productos " +
            "WHERE codigo REGEXP '^MED[0-9]+$'", nativeQuery = true)
    Integer maxNumeroCodigoMed();

    /** Cuántos productos usan el código (activos o dados de baja), sin contar el producto indicado. */
    @Query(value = "SELECT COUNT(*) FROM productos WHERE codigo = :codigo AND id_producto <> :idExcluir",
            nativeQuery = true)
    long contarPorCodigo(@Param("codigo") String codigo, @Param("idExcluir") Integer idExcluir);

    String STOCK_VENDIBLE = "(SELECT COALESCE(SUM(l.stockActual), 0) FROM LoteEntity l " +
            "WHERE l.producto = p AND l.fechaVencimiento >= :hoy)";

    String FILTRO_ESTADO_STOCK = "(:estadoStock IS NULL OR " +
            "(:estadoStock = 'AGOTADO' AND " + STOCK_VENDIBLE + " = 0) OR " +
            "(:estadoStock = 'CRITICO' AND " + STOCK_VENDIBLE + " > 0 AND " + STOCK_VENDIBLE + " <= p.stockMinimo) OR " +
            "(:estadoStock = 'NORMAL' AND " + STOCK_VENDIBLE + " > p.stockMinimo))";

    String FILTRO_INVENTARIO = "p.estado = 1 AND " +
            "(:idCategoria IS NULL OR :idCategoria = 0 OR p.categoria.idCategoria = :idCategoria) AND " +
            "(:query IS NULL OR :query = '' OR LOWER(REPLACE(p.nombre, ' ', '')) LIKE LOWER(CONCAT('%', REPLACE(:query, ' ', ''), '%'))) AND " +
            FILTRO_ESTADO_STOCK;

    @Query(value = "SELECT p FROM ProductoEntity p LEFT JOIN FETCH p.categoria WHERE " + FILTRO_INVENTARIO +
            " ORDER BY p.idProducto DESC",
            countQuery = "SELECT COUNT(p) FROM ProductoEntity p WHERE " + FILTRO_INVENTARIO)
    Page<ProductoEntity> buscarInventario(@Param("query") String query,
                                          @Param("idCategoria") Integer idCategoria,
                                          @Param("estadoStock") String estadoStock,
                                          @Param("hoy") LocalDate hoy,
                                          Pageable pageable);

    // ── Alertas de stock mínimo: vendible < mínimo (criterio estricto, igual que antes), en BD ──

    /**
     * Filtro de alertas: activos con stock vendible por debajo del mínimo. {@code :nivel}: nulo = todas,
     * «AGOTADOS» = vendible 0, «CRITICOS» = vendible mayor que 0. {@code :patron} (de {@code Busqueda.patron})
     * busca por código, nombre o principio activo ignorando espacios y mayúsculas.
     */
    String FILTRO_ALERTAS = "p.estado = 1 AND " + STOCK_VENDIBLE + " < p.stockMinimo AND " +
            "(:nivel IS NULL OR (:nivel = 'AGOTADOS' AND " + STOCK_VENDIBLE + " = 0) OR " +
            "(:nivel = 'CRITICOS' AND " + STOCK_VENDIBLE + " > 0)) AND " +
            "(:patron IS NULL OR " +
            "LOWER(REPLACE(p.codigo, ' ', '')) LIKE :patron ESCAPE '!' OR " +
            "LOWER(REPLACE(p.nombre, ' ', '')) LIKE :patron ESCAPE '!' OR " +
            "LOWER(REPLACE(COALESCE(p.principioActivo, ''), ' ', '')) LIKE :patron ESCAPE '!')";

    /** Mayor faltante (mínimo − vendible) primero; el id más reciente desempata para que las páginas no se repitan. */
    String ORDEN_ALERTAS = " ORDER BY (p.stockMinimo - " + STOCK_VENDIBLE + ") DESC, p.idProducto DESC";

    @Query(value = "SELECT p FROM ProductoEntity p LEFT JOIN FETCH p.categoria WHERE " + FILTRO_ALERTAS + ORDEN_ALERTAS,
            countQuery = "SELECT COUNT(p) FROM ProductoEntity p WHERE " + FILTRO_ALERTAS)
    Page<ProductoEntity> buscarAlertas(@Param("patron") String patron,
                                       @Param("nivel") String nivel,
                                       @Param("hoy") LocalDate hoy,
                                       Pageable pageable);

    @Query("SELECT p FROM ProductoEntity p LEFT JOIN FETCH p.categoria WHERE " + FILTRO_ALERTAS + ORDEN_ALERTAS)
    List<ProductoEntity> listarAlertas(@Param("patron") String patron,
                                       @Param("nivel") String nivel,
                                       @Param("hoy") LocalDate hoy);

    @Query("SELECT p.idProducto FROM ProductoEntity p WHERE " + FILTRO_ALERTAS + ORDEN_ALERTAS)
    List<Integer> idsAlertas(@Param("patron") String patron,
                             @Param("nivel") String nivel,
                             @Param("hoy") LocalDate hoy);

    @Query("SELECT COUNT(p) FROM ProductoEntity p WHERE " + FILTRO_ALERTAS)
    long contarAlertas(@Param("patron") String patron,
                       @Param("nivel") String nivel,
                       @Param("hoy") LocalDate hoy);

    /** Productos activos en un estado de stock (con {@code null}, todos los activos). Alimenta las tarjetas de resumen. */
    @Query("SELECT COUNT(p) FROM ProductoEntity p WHERE p.estado = 1 AND " + FILTRO_ESTADO_STOCK)
    long contarPorEstadoStock(@Param("estadoStock") String estadoStock, @Param("hoy") LocalDate hoy);

    @Query("SELECT COUNT(p) FROM ProductoEntity p WHERE p.estado = 1 AND EXISTS (SELECT 1 FROM LoteEntity l " +
            "WHERE l.producto = p AND l.stockActual > 0 AND l.fechaVencimiento >= :hoy AND l.fechaVencimiento <= :limite)")
    long contarPorVencer(@Param("hoy") LocalDate hoy, @Param("limite") LocalDate limite);
}