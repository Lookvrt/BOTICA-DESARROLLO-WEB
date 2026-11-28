package com.example.boticadesarrolloweb.repository;

import com.example.boticadesarrolloweb.entity.BajaLoteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public interface BajaLoteRepository extends JpaRepository<BajaLoteEntity, Integer> {

    /** Unidades dadas de baja de un lote (0 si ninguna). */
    @Query("SELECT COALESCE(SUM(b.cantidad), 0) FROM BajaLoteEntity b WHERE b.lote.idLote = :idLote")
    int sumCantidadByLote(@Param("idLote") Integer idLote);

    @Query("SELECT b.lote.idLote, SUM(b.cantidad) FROM BajaLoteEntity b " +
            "WHERE b.lote.idLote IN :ids GROUP BY b.lote.idLote")
    List<Object[]> sumCantidadPorLotes(@Param("ids") Collection<Integer> ids);

    /** Unidades dadas de baja por lote, en una sola consulta. Los lotes sin bajas no tienen entrada. */
    default Map<Integer, Integer> bajasPorLote(Collection<Integer> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sumCantidadPorLotes(ids).stream().collect(Collectors.toMap(
                fila -> ((Number) fila[0]).intValue(), fila -> ((Number) fila[1]).intValue()));
    }
}