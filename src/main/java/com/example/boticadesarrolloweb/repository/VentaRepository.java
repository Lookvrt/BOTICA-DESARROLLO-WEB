package com.example.boticadesarrolloweb.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.EstadoVenta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VentaRepository extends JpaRepository<VentaEntity, Integer> {

    @Query("SELECT COALESCE(SUM(v.total), 0) FROM VentaEntity v WHERE v.estado = :estado AND v.fechaVenta >= :inicio AND v.fechaVenta <= :fin")
    BigDecimal sumarTotalPorRangoFechas(@Param("estado") EstadoVenta estado,
                                        @Param("inicio") LocalDateTime inicio,
                                        @Param("fin") LocalDateTime fin);

    @Query("SELECT COALESCE(SUM(v.total), 0) FROM VentaEntity v WHERE v.estado = :estado")
    BigDecimal sumarTotalVentas(@Param("estado") EstadoVenta estado);

    long countByEstado(EstadoVenta estado);

    boolean existsByClienteIdCliente(Integer idCliente);

    /**
     * Filtro del listado de Ventas: cliente (razón social) o RUC contra el patrón de {@code Busqueda.patron}; con
     * {@code :publicoGeneral} también las ventas sin cliente (boletas del Punto de Venta). Rango de fechas con
     * límite superior exclusivo (el inicio del día siguiente al «Hasta»).
     */
    String FILTRO_LISTADO = "((:patron IS NULL OR (:publicoGeneral = true AND v.cliente IS NULL) OR " +
            "LOWER(REPLACE(c.razonSocial, ' ', '')) LIKE :patron ESCAPE '!' OR c.ruc LIKE :patron ESCAPE '!') AND " +
            "(:desde IS NULL OR v.fechaVenta >= :desde) AND " +
            "(:hastaExclusivo IS NULL OR v.fechaVenta < :hastaExclusivo))";

    /** Listado paginado del módulo Ventas. {@code orden}: «asc» = más antiguas primero; otro valor = más recientes. */
    @Query(value = "SELECT v FROM VentaEntity v LEFT JOIN FETCH v.cliente c JOIN FETCH v.usuario u WHERE " + FILTRO_LISTADO +
            " ORDER BY CASE WHEN :orden = 'asc' THEN v.fechaVenta END ASC, " +
            "CASE WHEN :orden = 'asc' THEN v.idVenta END ASC, " +
            "v.fechaVenta DESC, v.idVenta DESC",
            countQuery = "SELECT COUNT(v) FROM VentaEntity v LEFT JOIN v.cliente c WHERE " + FILTRO_LISTADO)
    Page<VentaEntity> buscarPaginado(@Param("patron") String patron,
                                     @Param("publicoGeneral") boolean publicoGeneral,
                                     @Param("desde") LocalDateTime desde,
                                     @Param("hastaExclusivo") LocalDateTime hastaExclusivo,
                                     @Param("orden") String orden,
                                     Pageable pageable);

    /** Último número de una serie (p. ej. 'F001-'); el relleno con ceros hace que MAX funcione como texto. */
    @Query(value = "SELECT v.numero_comprobante FROM ventas v " +
            "WHERE v.numero_comprobante LIKE CONCAT(:serie, '%') " +
            "ORDER BY LENGTH(v.numero_comprobante) DESC, v.numero_comprobante DESC LIMIT 1",
            nativeQuery = true)
    Optional<String> ultimoNumeroDeSerie(@Param("serie") String serie);

    List<VentaEntity> findTop7ByEstadoOrderByFechaVentaDesc(EstadoVenta estado);

    @Query(value = "SELECT p.nombre FROM detalle_ventas dv " +
            "JOIN productos p ON dv.id_producto = p.id_producto " +
            "JOIN ventas v ON dv.id_venta = v.id_venta " +
            "WHERE v.estado = 'REGISTRADA' " +
            "GROUP BY p.id_producto, p.nombre " +
            "ORDER BY SUM(dv.cantidad) DESC LIMIT 1", nativeQuery = true)
    String obtenerProductoMasVendido();

    // 1. Ventas de Hoy por Hora (08:00 a 22:00)
    @Query(value = "SELECT HOUR(v.fecha_venta) as hora, SUM(v.total) as total " +
            "FROM ventas v " +
            "WHERE v.estado = 'REGISTRADA' " +
            "AND v.fecha_venta >= :inicio AND v.fecha_venta <= :fin " +
            "GROUP BY HOUR(v.fecha_venta) " +
            "ORDER BY hora ASC", nativeQuery = true)
    List<Object[]> obtenerVentasHoyPorHora(@Param("inicio") LocalDateTime inicio,
                                           @Param("fin") LocalDateTime fin);

    // 2. Ventas por Día (Últimos N días)
    // La fecha se devuelve como texto (yyyy-MM-dd): un DATE llegaría como java.sql.Date y su toString()
    // depende de la zona horaria de la JVM, lo que corría las barras un día según el entorno.
    @Query(value = "SELECT DATE_FORMAT(v.fecha_venta, '%Y-%m-%d') as fecha, SUM(v.total) as total " +
            "FROM ventas v " +
            "WHERE v.estado = 'REGISTRADA' AND v.fecha_venta >= :desde " +
            "GROUP BY DATE_FORMAT(v.fecha_venta, '%Y-%m-%d') " +
            "ORDER BY fecha ASC", nativeQuery = true)
    List<Object[]> obtenerVentasDiariasDesde(@Param("desde") LocalDateTime desde);

    @Query("SELECT v FROM VentaEntity v LEFT JOIN FETCH v.usuario " +
            "WHERE (:estado IS NULL OR v.estado = :estado) " +
            "AND (:inicio IS NULL OR v.fechaVenta >= :inicio) " +
            "AND (:fin IS NULL OR v.fechaVenta <= :fin) " +
            "ORDER BY v.fechaVenta DESC")
    List<VentaEntity> buscarVentasParaReporte(
            @Param("estado") EstadoVenta estado,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);
}