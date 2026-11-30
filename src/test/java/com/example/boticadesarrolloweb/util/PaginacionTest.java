package com.example.boticadesarrolloweb.util;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PaginacionTest {

    @Test
    void laPaginaSeNumeraDesdeUnoYLosValoresInvalidosCaenEnLaPrimera() {
        assertEquals(0, Paginacion.de(1).getPageNumber());
        assertEquals(4, Paginacion.de(5).getPageNumber());
        assertEquals(0, Paginacion.de(null).getPageNumber());
        assertEquals(0, Paginacion.de(0).getPageNumber());
        assertEquals(0, Paginacion.de(-7).getPageNumber());
        assertEquals(Paginacion.TAMANO, Paginacion.de(3).getPageSize());
        assertEquals(10, Paginacion.TAMANO);
    }

    @Test
    void unaPaginaGigantesNoDesbordaElDesplazamiento() {
        Pageable p = Paginacion.de(Integer.MAX_VALUE);
        assertTrue(p.getOffset() > 0 && p.getOffset() < Long.MAX_VALUE);
    }

    /** Simula una consulta sobre 23 elementos. */
    private static Page<Integer> consulta23(Pageable pageable) {
        List<Integer> todos = new ArrayList<>();
        for (int i = 1; i <= 23; i++) {
            todos.add(i);
        }
        int desde = (int) Math.min(pageable.getOffset(), todos.size());
        int hasta = Math.min(desde + pageable.getPageSize(), todos.size());
        return new PageImpl<>(todos.subList(desde, hasta), pageable, todos.size());
    }

    @Test
    void siLaPaginaNoExisteSeUsaLaUltima() {
        Page<Integer> p = Paginacion.consultar(99, PaginacionTest::consulta23);
        assertEquals(2, p.getNumber());
        assertEquals(List.of(21, 22, 23), p.getContent());
    }

    @Test
    void conResultadosVaciosNoSeReintenta() {
        Page<Integer> p = Paginacion.consultar(5, pageable -> new PageImpl<>(List.of(), pageable, 0));
        assertEquals(0, p.getTotalElements());
        assertTrue(p.isEmpty());
    }

    @Test
    void laBaseCodificaYOmiteLosFiltrosVacios() {
        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", "para cetamol & más");
        filtros.put("categoria", null);
        filtros.put("stock", "  ");
        filtros.put("orden", "desc");

        assertEquals("/x?q=para%20cetamol%20%26%20m%C3%A1s&orden=desc&", Paginacion.base("/x", filtros));
        assertEquals("/x?", Paginacion.base("/x", Map.of()));
    }
}