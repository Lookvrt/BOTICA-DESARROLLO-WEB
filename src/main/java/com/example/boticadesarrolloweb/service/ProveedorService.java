package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.model.Proveedor;
import com.example.boticadesarrolloweb.repository.CompraRepository;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import com.example.boticadesarrolloweb.util.Busqueda;
import com.example.boticadesarrolloweb.util.Paginacion;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProveedorService {
    private final ProveedorRepository proveedorRepository;
    private final CompraRepository compraRepository;

    public ProveedorService(ProveedorRepository proveedorRepository, CompraRepository compraRepository) {
        this.proveedorRepository = proveedorRepository;
        this.compraRepository = compraRepository;
    }

    /** Todos los proveedores activos de la A a la Z (para el selector de Compras). */
    @Transactional(readOnly = true)
    public List<ProveedorEntity> listarProveedores() {
        return proveedorRepository.buscarYOrdenarPorRazonSocial(null, "asc");
    }

    @Transactional
    public ProveedorEntity guardarProveedor(Proveedor proveedor) {
        String rucLimpio = (proveedor.getRuc() != null && !proveedor.getRuc().trim().isEmpty())
                ? proveedor.getRuc().trim()
                : null;

        if (rucLimpio != null) {
            boolean rucDuplicado = (proveedor.getIdProveedor() == null)
                    ? proveedorRepository.existsByRuc(rucLimpio)
                    : proveedorRepository.existsByRucAndIdProveedorNot(rucLimpio, proveedor.getIdProveedor());

            if (rucDuplicado) {
                throw new NegocioException("El RUC " + rucLimpio + " ya se encuentra registrado en otro proveedor.");
            }
        }

        ProveedorEntity entidad = proveedor.getIdProveedor() != null
                ? buscarPorId(proveedor.getIdProveedor())
                : new ProveedorEntity();

        entidad.setRazonSocial(proveedor.getRazonSocial().trim());
        entidad.setRuc(rucLimpio);
        entidad.setDireccion(vacioANulo(proveedor.getDireccion()));
        entidad.setTelefono(vacioANulo(proveedor.getTelefono()));
        entidad.setCorreo(vacioANulo(proveedor.getCorreo()));
        entidad.setEstado(proveedor.getEstado() == null ? 1 : proveedor.getEstado());

        return proveedorRepository.save(entidad);
    }

    /**
     * Elimina el proveedor. Si ya tiene compras registradas no se puede borrar (las compras lo referencian):
     * en ese caso se desactiva. Devuelve true si se eliminó y false si se desactivó.
     */
    @Transactional
    public boolean eliminarProveedor(Integer id) {
        ProveedorEntity proveedor = buscarPorId(id);
        if (compraRepository.existsByProveedorIdProveedor(id)) {
            proveedor.setEstado(0);
            return false;
        }
        proveedorRepository.delete(proveedor);
        return true;
    }

    @Transactional(readOnly = true)
    public ProveedorEntity buscarPorId(Integer id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new NegocioException("Proveedor no encontrado."));
    }

    @Transactional(readOnly = true)
    public Page<ProveedorEntity> paginar(String query, String orden, Integer pagina) {
        String patron = Busqueda.patron(query);
        return Paginacion.consultar(pagina, pageable -> proveedorRepository.buscarPaginado(patron, orden, pageable));
    }

    private String vacioANulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}