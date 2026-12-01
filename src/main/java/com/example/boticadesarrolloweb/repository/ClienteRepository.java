package com.example.boticadesarrolloweb.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.ClienteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<ClienteEntity, Integer> {

    /** Razón social o RUC contra el patrón de {@code Busqueda.patron} (sin espacios, sin distinguir mayúsculas). */
    String FILTRO_BUSQUEDA = "(:patron IS NULL OR " +
            "LOWER(REPLACE(c.razonSocial, ' ', '')) LIKE :patron ESCAPE '!' OR c.ruc LIKE :patron ESCAPE '!')";

    @Query(value = "SELECT c FROM ClienteEntity c WHERE " + FILTRO_BUSQUEDA + " ORDER BY " +
            "CASE WHEN :orden = 'desc' THEN c.razonSocial END DESC, " +
            "CASE WHEN :orden = 'asc' OR :orden IS NULL OR :orden = '' THEN c.razonSocial END ASC, " +
            "c.idCliente ASC",
            countQuery = "SELECT COUNT(c) FROM ClienteEntity c WHERE " + FILTRO_BUSQUEDA)
    Page<ClienteEntity> buscarPaginado(@Param("patron") String patron,
                                       @Param("orden") String orden,
                                       Pageable pageable);

    List<ClienteEntity> findByEstadoOrderByRazonSocialAsc(Integer estado);

    Optional<ClienteEntity> findByRuc(String ruc);
}
