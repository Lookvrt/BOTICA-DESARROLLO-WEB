package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoteService {

    private final LoteRepository loteRepository;
    private final BloqueoService bloqueoService;

    public List<LoteEntity> listarPorProducto(Integer idProducto) {
        return loteRepository.findByProductoIdProductoOrderByFechaVencimientoAsc(idProducto);
    }

    public List<LoteEntity> listarDisponiblesPorProducto(Integer idProducto) {
        return loteRepository.findLotesDisponiblesByProductoId(idProducto);
    }

    public Integer calcularStockTotal(Integer idProducto) {
        return loteRepository.sumStockByProductoId(idProducto);
    }

    public Optional<LoteEntity> buscarPorId(Integer idLote) {
        return loteRepository.findById(idLote);
    }

    public boolean existeLoteEnProducto(Integer idProducto, String numeroLote) {
        return loteRepository.existsByProductoIdProductoAndNumeroLoteIgnoreCase(idProducto, numeroLote);
    }

    public LoteEntity guardar(LoteEntity lote) {
        if (lote.getStockActual() == null) {
            lote.setStockActual(lote.getCantidadInicial() != null ? lote.getCantidadInicial() : 0);
        }
        return loteRepository.save(lote);
    }

    /**
     * Da de baja un lote vencido: deja su stock en 0 y el lote queda como historial (no se borra, porque las
     * compras y ventas que lo usaron lo referencian). Un lote sin stock ya no cuenta en ninguna parte y la
     * pantalla de lotes lo oculta por defecto.
     */
    @Transactional
    public LoteEntity darDeBajaVencido(Integer idLote) {
        LoteEntity lote = loteRepository.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("El lote no existe."));
        bloqueoService.bloquear(lote);

        if (!lote.getFechaVencimiento().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Solo se pueden dar de baja lotes vencidos.");
        }
        int unidades = lote.getStockActual() != null ? lote.getStockActual() : 0;
        if (unidades == 0) {
            throw new IllegalArgumentException("El lote ya no tiene stock.");
        }
        lote.setStockActual(0);
        log.info("Lote {} (id {}) dado de baja por vencimiento: {} unidades retiradas del inventario.",
                lote.getNumeroLote(), lote.getIdLote(), unidades);
        return lote;
    }

    public List<LoteEntity> listarProximosAVencer(int dias) {
        LocalDate hoy = LocalDate.now();
        LocalDate limite = hoy.plusDays(dias);
        return loteRepository.findByFechaVencimientoBetweenOrderByFechaVencimientoAsc(hoy, limite);
    }

    public List<LoteEntity> listarVencidos() {
        return loteRepository.findByFechaVencimientoBeforeOrderByFechaVencimientoAsc(LocalDate.now());
    }
}
