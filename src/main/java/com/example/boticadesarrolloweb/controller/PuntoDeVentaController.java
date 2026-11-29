package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.enums.MetodoPago;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.ProductoVenta;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.VentaRequest;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.VentaResponse;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import com.example.boticadesarrolloweb.service.PuntoVentaService;
import com.example.boticadesarrolloweb.exception.VentaException;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import com.example.boticadesarrolloweb.service.ProductoService;

import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class PuntoDeVentaController {

    private final PuntoVentaService puntoVentaService;
    private final UsuarioRepository usuarioRepository;
    private final ProductoService productoService;

    @GetMapping("/punto-de-venta")
    public String mostrarPuntoVenta(Model model) {
        List<InventarioItemDto> productosDisponibles = productoService.listarInventario(null, null, null)
                .stream()
                .filter(item -> item.getStockVendible() != null && item.getStockVendible() > 0)
                .toList();

        model.addAttribute("productos", productosDisponibles);
        model.addAttribute("metodosPago", MetodoPago.values());
        return "punto-de-venta";
    }

    @GetMapping("/punto-de-venta/api/productos")
    @ResponseBody
    public List<ProductoVenta> buscarProductos(@RequestParam(name = "q", required = false) String q) {
        return puntoVentaService.buscarProductos(q);
    }

    /** Los errores (VentaException → 400, inesperados → 500) los responde el GlobalExceptionHandler como JSON. */
    @PostMapping("/punto-de-venta/api/registrar")
    @ResponseBody
    public VentaResponse registrar(@RequestBody VentaRequest request,
                                   HttpSession session,
                                   Authentication authentication) {
        return puntoVentaService.registrarVenta(request, resolverUsuario(session, authentication));
    }

    /** ID del usuario logueado: primero de la sesión; si no está (p. ej. remember-me), por su nombre de usuario. */
    private static final String MSG_USUARIO_NO_IDENTIFICADO = "No se pudo identificar al usuario de la sesión.";

    private Integer resolverUsuario(HttpSession session, Authentication authentication) {
        Object id = session.getAttribute("usuario_autenticado_id");
        if (id instanceof Integer idUsuario) {
            return idUsuario;
        }
        if (authentication == null) {
            throw new VentaException(MSG_USUARIO_NO_IDENTIFICADO);
        }
        String nombre = authentication.getName();
        return usuarioRepository.findByUsuario(nombre)
                .or(() -> usuarioRepository.findByEmail(nombre))
                .map(u -> u.getIdUsuario())
                .orElseThrow(() -> new VentaException(MSG_USUARIO_NO_IDENTIFICADO));
    }
}
