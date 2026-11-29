package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.enums.MotivoBaja;
import com.example.boticadesarrolloweb.repository.BajaLoteRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.example.boticadesarrolloweb.exception.NegocioException;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Prueba de integración contra la BD configurada. @Transactional hace ROLLBACK al final de cada test:
 * no quedan lotes ni bajas en la base compartida.
 */
@SpringBootTest
@Transactional
class LoteBajaServiceTest {

    @Autowired LoteService loteService;
    @Autowired LoteRepository loteRepository;
    @Autowired BajaLoteRepository bajaLoteRepository;
    @Autowired ProductoRepository productoRepository;
    @Autowired UsuarioRepository usuarioRepository;

    private Integer idAdmin() {
        var admin = usuarioRepository.findByUsuario("admin");
        assumeTrue(admin.isPresent(), "No existe el usuario admin para probar");
        return admin.get().getIdUsuario();
    }

    private LoteEntity lote(LocalDate vencimiento, int stock) {
        var producto = productoRepository.findAll().stream().filter(prod -> prod.getEstado() == 1).findFirst();
        assumeTrue(producto.isPresent(), "No hay productos para probar");
        ProductoEntity p = producto.get();
        return loteRepository.save(LoteEntity.builder()
                .producto(p)
                .numeroLote("TBAJA-" + System.nanoTime())
                .fechaFabricacion(FechaBotica.hoy().minusYears(1))
                .fechaVencimiento(vencimiento)
                .cantidadInicial(stock)
                .stockActual(stock)
                .precioCompra(BigDecimal.TEN)
                .build());
    }

    @Test
    void bajaParcialPorDanoDescuentaStockYRegistraLaBaja() {
        LoteEntity l = lote(FechaBotica.hoy().plusYears(1), 10);

        loteService.darDeBaja(l.getIdLote(), 4, MotivoBaja.DANADO, idAdmin());

        assertEquals(6, loteRepository.findById(l.getIdLote()).orElseThrow().getStockActual());
        assertEquals(4, bajaLoteRepository.sumCantidadByLote(l.getIdLote()));
    }

    @Test
    void loteVencidoSePuedeDarDeBajaCompleto() {
        LoteEntity l = lote(FechaBotica.hoy().minusDays(3), 5);

        loteService.darDeBaja(l.getIdLote(), 5, MotivoBaja.VENCIDO, idAdmin());

        assertEquals(0, loteRepository.findById(l.getIdLote()).orElseThrow().getStockActual());
    }

    @Test
    void motivoVencidoSoloAplicaALotesVencidos() {
        LoteEntity l = lote(FechaBotica.hoy().plusYears(1), 10);

        assertThrows(NegocioException.class,
                () -> loteService.darDeBaja(l.getIdLote(), 1, MotivoBaja.VENCIDO, idAdmin()));
        assertEquals(10, loteRepository.findById(l.getIdLote()).orElseThrow().getStockActual());
    }

    @Test
    void noPermiteRetirarMasUnidadesQueElStock() {
        LoteEntity l = lote(FechaBotica.hoy().plusYears(1), 10);

        assertThrows(NegocioException.class,
                () -> loteService.darDeBaja(l.getIdLote(), 11, MotivoBaja.DANADO, idAdmin()));
        assertEquals(0, bajaLoteRepository.sumCantidadByLote(l.getIdLote()));
    }
}