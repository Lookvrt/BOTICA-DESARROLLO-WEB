package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.model.Proveedor;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.util.Paginacion;
import org.springframework.data.domain.Page;

import java.util.List;

@Service
public class ProveedorService {
    private final ProveedorRepository proveedorRepository;

    public ProveedorService(ProveedorRepository proveedorRepository) {
        this.proveedorRepository = proveedorRepository;
    }

    @Transactional(readOnly = true)
    public List<ProveedorEntity> listarProveedores() {
        return listarProveedores(null, "asc");
    }

    @Transactional(readOnly = true)
    public List<ProveedorEntity> listarProveedores(String query, String orden) {
        String queryLimpia = (query != null) ? query.trim() : null;
        return proveedorRepository.buscarYOrdenarPorRazonSocial(queryLimpia, orden);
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

        ProveedorEntity entidad;

        if (proveedor.getIdProveedor() != null) {
            entidad = proveedorRepository.findById(proveedor.getIdProveedor())
                    .orElseThrow(() -> new NegocioException("Proveedor no encontrado."));
        } else {
            entidad = new ProveedorEntity();
            entidad.setEstado(1);
        }

        entidad.setRazonSocial(proveedor.getRazonSocial().trim());
        entidad.setRuc(rucLimpio);
        entidad.setDireccion(vacioANulo(proveedor.getDireccion()));
        entidad.setTelefono(vacioANulo(proveedor.getTelefono()));
        entidad.setCorreo(vacioANulo(proveedor.getCorreo()));

        return proveedorRepository.save(entidad);
    }

    @Transactional
    public void eliminarProveedor(Integer id) {
        if (!proveedorRepository.existsById(id)) {
            throw new NegocioException("Proveedor no encontrado.");
        }

        proveedorRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public ProveedorEntity buscarPorId(Integer id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new NegocioException("Proveedor no encontrado."));
    }

    @Transactional(readOnly = true)
    public Page<ProveedorEntity> paginar(String query, String orden, Integer pagina) {
        String queryLimpia = (query != null) ? query.trim() : null;
        return Paginacion.consultar(pagina, pageable -> proveedorRepository.buscarPaginado(queryLimpia, orden, pageable));
    }

    private String vacioANulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}