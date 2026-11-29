package com.example.boticadesarrolloweb.security;

import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.Rol;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/** El login con Google debe enviar a cada rol a la misma pantalla que el login con clave ({@link Rol#rutaInicio()}). */
@ExtendWith(MockitoExtension.class)
class OAuth2LoginSuccessHandlerTest {

    @Mock UsuarioRepository usuarioRepository;
    @Mock LoginAttemptService loginAttemptService;

    private String destinoPara(Rol rol) throws Exception {
        UsuarioEntity usuario = UsuarioEntity.builder()
                .idUsuario(7).usuario("u").nombres("Nombre").email("u@botica.com").rol(rol).estado(1).build();
        when(usuarioRepository.findByEmailIgnoreCase("u@botica.com")).thenReturn(Optional.of(usuario));

        OAuth2User principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")), Map.of("email", "u@botica.com"), "email");
        OAuth2AuthenticationToken auth = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google");

        MockHttpServletResponse response = new MockHttpServletResponse();
        new OAuth2LoginSuccessHandler(usuarioRepository, loginAttemptService)
                .onAuthenticationSuccess(new MockHttpServletRequest(), response, auth);
        return response.getRedirectedUrl();
    }

    @Test
    void administradorVaAlDashboard() throws Exception {
        assertEquals("/dashboard", destinoPara(Rol.ADMINISTRADOR));
    }

    @Test
    void vendedorVaAlPuntoDeVenta() throws Exception {
        assertEquals("/punto-de-venta", destinoPara(Rol.VENDEDOR));
    }

    @Test
    void almaceneroVaALasComprasComoEnElLoginConClave() throws Exception {
        assertEquals("/compras", destinoPara(Rol.ALMACENERO));
    }
}