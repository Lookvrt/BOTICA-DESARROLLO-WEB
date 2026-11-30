package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Paginación de Proveedores y Usuarios (la BD de pruebas arranca vacía: cada test crea 12 registros). */
@SpringBootTest
@Transactional
class ListadosPaginadosTest {

    @Autowired ProveedorService proveedorService;
    @Autowired UsuarioService usuarioService;
    @Autowired DatosPrueba datos;

    @Test
    void proveedoresSePaginanDeADiezSinRepetirFilas() {
        for (int i = 0; i < 12; i++) {
            datos.proveedor();
        }

        Page<ProveedorEntity> p1 = proveedorService.paginar("proveedor de prueba", "asc", 1);
        Page<ProveedorEntity> p2 = proveedorService.paginar("proveedor de prueba", "asc", 2);

        assertEquals(12, p1.getTotalElements());
        assertEquals(2, p1.getTotalPages());
        assertEquals(10, p1.getNumberOfElements());
        assertEquals(2, p2.getNumberOfElements());
        List<Integer> ids = new ArrayList<>();
        p1.forEach(p -> ids.add(p.getIdProveedor()));
        p2.forEach(p -> ids.add(p.getIdProveedor()));
        assertEquals(12, Set.copyOf(ids).size());
    }

    @Test
    void elOrdenDescendenteInvierteElAscendenteDeUnExtremoAOtro() {
        for (int i = 0; i < 12; i++) {
            datos.proveedor();
        }
        Page<ProveedorEntity> ascP1 = proveedorService.paginar(null, "asc", 1);
        Page<ProveedorEntity> descP2 = proveedorService.paginar(null, "desc", 2);

        assertEquals(ascP1.getContent().get(0).getIdProveedor(),
                descP2.getContent().get(descP2.getNumberOfElements() - 1).getIdProveedor());
    }

    @Test
    void proveedoresUnaPaginaFueraDeRangoMuestraLaUltima() {
        for (int i = 0; i < 12; i++) {
            datos.proveedor();
        }
        Page<ProveedorEntity> p = proveedorService.paginar(null, "asc", 50);
        assertEquals(1, p.getNumber());
        assertEquals(2, p.getNumberOfElements());
    }

    @Test
    void usuariosSePaginanYElIdDesempataLosNombresIguales() {
        for (int i = 0; i < 12; i++) {
            datos.administrador();   // todos se llaman «Usuario»: sin desempate las páginas podrían repetirse
        }

        Page<UsuarioEntity> p1 = usuarioService.paginar("usuario", "asc", 1);
        Page<UsuarioEntity> p2 = usuarioService.paginar("usuario", "asc", 2);

        assertEquals(12, p1.getTotalElements());
        assertEquals(10, p1.getNumberOfElements());
        assertEquals(2, p2.getNumberOfElements());
        List<Integer> ids = new ArrayList<>();
        p1.forEach(u -> ids.add(u.getIdUsuario()));
        p2.forEach(u -> ids.add(u.getIdUsuario()));
        assertEquals(12, Set.copyOf(ids).size());
        assertEquals(ids.stream().sorted().toList(), ids, "Con nombres iguales el orden es por id ascendente");
    }
}