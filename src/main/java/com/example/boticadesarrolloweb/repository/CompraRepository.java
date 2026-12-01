package com.example.boticadesarrolloweb.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.CompraEntity;
import com.example.boticadesarrolloweb.enums.EstadoCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface CompraRepository extends JpaRepository<CompraEntity, Integer> {

    boolean existsByProveedorIdProveedor(Integer idProveedor);

    @Query("SELECT COALESCE(SUM(c.total), 0) FROM CompraEntity c WHERE c.estado = :estado AND c.fechaCompra >= :inicio AND c.fechaCompra <= :fin")
    BigDecimal sumarTotalPorRangoFechas(@Param("estado") EstadoCompra estado,
                                        @Param("inicio") LocalDateTime inicio,
                                        @Param("fin") LocalDateTime fin);

    /** Proveedor contra el patrón de {@code Busqueda.patron} y rango de fechas con límite superior exclusivo. */
    String FILTRO_LISTADO = "c.estado = :estado AND " +
            "(:patron IS NULL OR LOWER(REPLACE(pr.razonSocial, ' ', '')) LIKE :patron ESCAPE '!') AND " +
            "(:desde IS NULL OR c.fechaCompra >= :desde) AND " +
            "(:hastaExclusivo IS NULL OR c.fechaCompra < :hastaExclusivo)";

    /** Listado paginado de compras. {@code orden}: «asc» = más antiguas primero; otro valor = más recientes. */
    @Query(value = "SELECT c FROM CompraEntity c JOIN FETCH c.proveedor pr WHERE " + FILTRO_LISTADO +
            " ORDER BY CASE WHEN :orden = 'asc' THEN c.fechaCompra END ASC, " +
            "CASE WHEN :orden = 'asc' THEN c.idCompra END ASC, " +
            "c.fechaCompra DESC, c.idCompra DESC",
            countQuery = "SELECT COUNT(c) FROM CompraEntity c JOIN c.proveedor pr WHERE " + FILTRO_LISTADO)
    Page<CompraEntity> buscarPaginado(@Param("patron") String patron,
                                      @Param("estado") EstadoCompra estado,
                                      @Param("desde") LocalDateTime desde,
                                      @Param("hastaExclusivo") LocalDateTime hastaExclusivo,
                                      @Param("orden") String orden,
                                      Pageable pageable);
}