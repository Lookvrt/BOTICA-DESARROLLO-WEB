package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.repository.CategoriaRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.util.FechaBotica;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Datos de prueba propios: cada test crea lo que necesita en vez de depender de lo que haya en la BD. */
final class InventarioFixtures {

    private InventarioFixtures() {
    }

    /**
     * Crea un producto activo con hasta dos lotes: uno vencido (con {@code vencidas} unidades) y uno
     * vigente (con {@code vigentes}). Debe llamarse dentro de una transacción de prueba (se revierte sola).
     */
    static ProductoEntity productoConLotes(ProductoRepository productos, LoteRepository lotes,
                                           CategoriaRepository categorias, String sufijo,
                                           int stockMinimo, int vencidas, int vigentes) {
        var categoria = categorias.findByEstado(1).stream().findFirst();
        assumeTrue(categoria.isPresent(), "No hay categorías activas para armar el producto de prueba");

        ProductoEntity p = productos.save(ProductoEntity.builder()
                .codigo("T3" + sufijo + (System.nanoTime() % 1_000_000_000L))
                .nombre("TEST STOCK VENDIBLE " + sufijo)
                .categoria(categoria.get())
                .precioCompra(new BigDecimal("1.00"))
                .precioVenta(new BigDecimal("2.00"))
                .stockMinimo(stockMinimo)
                .build());
        if (vencidas > 0) {
            lotes.save(lote(p, "VENC", FechaBotica.hoy().minusDays(10), vencidas));
        }
        if (vigentes > 0) {
            lotes.save(lote(p, "VIG", FechaBotica.hoy().plusYears(1), vigentes));
        }
        return p;
    }

    private static LoteEntity lote(ProductoEntity p, String prefijo, LocalDate vencimiento, int unidades) {
        return LoteEntity.builder()
                .producto(p)
                .numeroLote(prefijo + "-" + p.getIdProducto())
                .fechaFabricacion(FechaBotica.hoy().minusYears(2))
                .fechaVencimiento(vencimiento)
                .cantidadInicial(unidades)
                .stockActual(unidades)
                .precioCompra(BigDecimal.ONE)
                .build();
    }
}
