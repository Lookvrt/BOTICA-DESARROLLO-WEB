package com.example.boticadesarrolloweb.enums;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RolTest {

    @Test
    void cadaRolTieneSuPantallaDeInicio() {
        assertEquals("/dashboard", Rol.ADMINISTRADOR.rutaInicio());
        assertEquals("/punto-de-venta", Rol.VENDEDOR.rutaInicio());
        assertEquals("/compras", Rol.ALMACENERO.rutaInicio());
    }

    @Test
    void todosLosRolesDefinenUnaRutaAbsoluta() {
        for (Rol rol : Rol.values()) {
            assertTrue(rol.rutaInicio().startsWith("/"), "Ruta de inicio inválida para " + rol);
            assertEquals("redirect:" + rol.rutaInicio(), rol.redireccion());
        }
    }

    @Test
    void convierteLaAutoridadDeSpringSecurityEnSuRol() {
        assertEquals(Optional.of(Rol.VENDEDOR), Rol.desdeAutoridad("ROLE_VENDEDOR"));
        assertEquals(Optional.of(Rol.ADMINISTRADOR), Rol.desdeAutoridad("ROLE_ADMINISTRADOR"));
        assertEquals(Optional.of(Rol.ALMACENERO), Rol.desdeAutoridad("ROLE_ALMACENERO"));
    }

    @Test
    void ignoraAutoridadesQueNoSonRolesDelSistema() {
        assertEquals(Optional.empty(), Rol.desdeAutoridad("ROLE_INVITADO"));
        assertEquals(Optional.empty(), Rol.desdeAutoridad("VENDEDOR"));
        assertEquals(Optional.empty(), Rol.desdeAutoridad("SCOPE_email"));
        assertEquals(Optional.empty(), Rol.desdeAutoridad(null));
    }
}