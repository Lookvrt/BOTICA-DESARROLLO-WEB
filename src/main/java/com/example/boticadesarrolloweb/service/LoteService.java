package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.BajaLoteEntity;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.MotivoBaja;
import com.example.boticadesarrolloweb.repository.BajaLoteRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoteService {

    private final LoteRepository loteRepository;
    private final BloqueoService bloqueoService;
    private final BajaLoteRepository bajaLoteRepository;
    private final UsuarioRepository usuarioRepository;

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
     * Retira unidades de un lote del inventario (total o parcial) y deja constancia: motivo, cantidad,
     * fecha y usuario. El lote NO se borra: las compras y ventas que lo usaron lo siguen referenciando.
     * Un lote sin stock ya no cuenta en ninguna parte y la pantalla de lotes lo oculta por defecto.
     *
     * @throws IllegalArgumentException si los datos no son válidos (mensaje apto para el usuario)
     */
    @Transactional
    public LoteEntity darDeBaja(Integer idLote, Integer cantidad, MotivoBaja motivo, Integer idUsuario) {
        if (motivo == null) {
            throw new IllegalArgumentException("Indica el motivo de la baja.");
        }
        if (cantidad == null || cantidad < 1) {
            throw new IllegalArgumentException("La cantidad a dar de baja debe ser al menos 1.");
        }
        LoteEntity lote = loteRepository.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("El lote no existe."));
        bloqueoService.bloquear(lote);

        int stock = lote.getStockActual() != null ? lote.getStockActual() : 0;
        if (stock == 0) {
            throw new IllegalArgumentException("El lote ya no tiene stock.");
        }
        if (cantidad > stock) {
            throw new IllegalArgumentException("Solo quedan " + stock + " unidades en el lote.");
        }
        if (motivo == MotivoBaja.VENCIDO && !lote.getFechaVencimiento().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("El motivo \"Vencido\" solo aplica a lotes vencidos.");
        }
        UsuarioEntity usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new IllegalArgumentException("No se pudo identificar al usuario de la sesión."));

        lote.setStockActual(stock - cantidad);
        bajaLoteRepository.save(BajaLoteEntity.builder()
                .lote(lote)
                .cantidad(cantidad)
                .motivo(motivo)
                .fecha(LocalDateTime.now(VentaService.ZONA_LIMA))
                .usuario(usuario)
                .build());

        log.info("Baja de lote {} (id {}): {} unidades por {} registrada por '{}'.",
                lote.getNumeroLote(), lote.getIdLote(), cantidad, motivo, usuario.getUsuario());
        return lote;
    }

    /** Unidades dadas de baja por lote (para mostrarlas en la pantalla de lotes). */
    public Map<Integer, Integer> bajasPorLote(Collection<Integer> idsLote) {
        return bajaLoteRepository.bajasPorLote(idsLote);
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
