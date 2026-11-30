package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.Rol;
import com.example.boticadesarrolloweb.service.UsuarioService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.boticadesarrolloweb.util.Paginacion;
import org.springframework.data.domain.Page;
import java.util.LinkedHashMap;
import java.util.Map;

import java.util.List;

/**
 * Controlador para la gestión (CRUD) de usuarios del sistema.
 * Permite listar, buscar, registrar, editar y desactivar usuarios con roles.
 */
@Controller
@RequestMapping("/usuarios")
@RequiredArgsConstructor
public class UsuariosController {

    private final UsuarioService usuarioService;

    /**
     * Solo se aceptan del formulario los campos que el administrador realmente edita.
     * Evita que se envíen a mano estado, otpCode, intentosFallidos, bloqueadoHasta, etc.
     */
    @InitBinder
    public void restringirCamposEnlazables(WebDataBinder binder) {
        binder.setAllowedFields("idUsuario", "nombres", "apellidos", "usuario", "email", "clave", "rol");
    }

    // ─────────────────────────────────────────────────────────────
    // [1] Listar usuarios y búsqueda
    // ─────────────────────────────────────────────────────────────
    @GetMapping
    public String usuarios(@RequestParam(name = "q", required = false) String query,
                           @RequestParam(name = "orden", required = false, defaultValue = "asc") String orden,
                           @RequestParam(name = "pagina", required = false) Integer pagina,
                           Model model) {
        Page<UsuarioEntity> resultado = usuarioService.paginar(query, orden, pagina);

        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", query != null ? query.trim() : null);
        filtros.put("orden", "desc".equals(orden) ? "desc" : null);

        model.addAttribute("usuarios", resultado.getContent());
        model.addAttribute("pagina", resultado);
        model.addAttribute("paginaBase", Paginacion.base("/usuarios", filtros));
        model.addAttribute("totalUsuarios", resultado.getTotalElements());
        model.addAttribute("query", query);
        model.addAttribute("orden", orden);
        model.addAttribute("roles", Rol.values());

        return "usuarios";
    }

    // ─────────────────────────────────────────────────────────────
    // [2] Guardar usuario (Crear o Actualizar)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/guardar")
    public String guardar(@ModelAttribute UsuarioEntity usuario,
                          RedirectAttributes redirectAttributes) {
        boolean esNuevo = (usuario.getIdUsuario() == null || usuario.getIdUsuario() == 0);

        if (esNuevo) {
            if (usuarioService.existeUsuario(usuario.getUsuario().trim())) {
                redirectAttributes.addFlashAttribute("error",
                        "El nombre de usuario '" + usuario.getUsuario() + "' ya está registrado.");
                return "redirect:/usuarios";
            }

            if (usuarioService.existeEmail(usuario.getEmail().trim())) {
                redirectAttributes.addFlashAttribute("error",
                        "El correo electrónico '" + usuario.getEmail() + "' ya está registrado.");
                return "redirect:/usuarios";
            }

            if (usuario.getClave() == null || usuario.getClave().isBlank()) {
                redirectAttributes.addFlashAttribute("error",
                        "Debe ingresar una contraseña para el nuevo usuario.");
                return "redirect:/usuarios";
            }

            usuarioService.crear(usuario);
            redirectAttributes.addFlashAttribute("mensaje",
                    "Usuario '" + usuario.getUsuario() + "' registrado exitosamente.");
        } else {
            UsuarioEntity actual = usuarioService.buscarPorId(usuario.getIdUsuario()).orElse(null);
            if (actual != null) {
                if (!actual.getUsuario().equalsIgnoreCase(usuario.getUsuario().trim())
                        && usuarioService.existeUsuario(usuario.getUsuario().trim())) {
                    redirectAttributes.addFlashAttribute("error",
                            "El nombre de usuario '" + usuario.getUsuario() + "' ya pertenece a otra persona.");
                    return "redirect:/usuarios";
                }

                if (!actual.getEmail().equalsIgnoreCase(usuario.getEmail().trim())
                        && usuarioService.existeEmail(usuario.getEmail().trim())) {
                    redirectAttributes.addFlashAttribute("error",
                            "El correo electrónico '" + usuario.getEmail() + "' ya pertenece a otra persona.");
                    return "redirect:/usuarios";
                }
            }

            usuarioService.actualizar(usuario);
            redirectAttributes.addFlashAttribute("mensaje",
                    "Usuario '" + usuario.getUsuario() + "' actualizado exitosamente.");
        }

        return "redirect:/usuarios";
    }

    // ─────────────────────────────────────────────────────────────
    // [3] Eliminar usuario (Soft delete)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable("id") Integer id,
                           HttpSession session,
                           RedirectAttributes redirectAttributes) {
        Integer usuarioEnSesionId = (Integer) session.getAttribute("usuario_autenticado_id");
        if (usuarioEnSesionId != null && usuarioEnSesionId.equals(id)) {
            redirectAttributes.addFlashAttribute("error",
                    "No puedes eliminar tu propia cuenta en sesión activa.");
            return "redirect:/usuarios";
        }

        usuarioService.eliminar(id);
        redirectAttributes.addFlashAttribute("mensaje", "Usuario eliminado correctamente.");

        return "redirect:/usuarios";
    }

    // ─────────────────────────────────────────────────────────────
    // [4] Desbloquear cuenta de usuario bloqueada por fuerza bruta (24h)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/desbloquear/{id}")
    public String desbloquear(@PathVariable("id") Integer id, RedirectAttributes redirectAttributes) {
        usuarioService.desbloquear(id);
        redirectAttributes.addFlashAttribute("mensaje", "Cuenta de usuario desbloqueada correctamente.");
        return "redirect:/usuarios";
    }
}