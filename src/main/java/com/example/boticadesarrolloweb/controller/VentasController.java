package com.example.boticadesarrolloweb.controller;

import java.util.Map;
import java.util.LinkedHashMap;
import java.time.LocalDate;
import com.example.boticadesarrolloweb.util.Paginacion;
import com.example.boticadesarrolloweb.util.Busqueda;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.MetodoPago;
import com.example.boticadesarrolloweb.model.PuntoVentaDto.ProductoVenta;
import com.example.boticadesarrolloweb.model.Venta;
import com.example.boticadesarrolloweb.service.ClienteService;
import com.example.boticadesarrolloweb.service.GestionVentaService;
import com.example.boticadesarrolloweb.service.PuntoVentaService;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.exception.VentaException;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Módulo Ventas (/ventas): listado de todas las ventas y facturas a clientes.
 * El Punto de Venta (/punto-de-venta) sigue siendo la caja rápida con boleta.
 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/ventas")
public class VentasController {

    private final GestionVentaService gestionVentaService;
    private final PuntoVentaService puntoVentaService;
    private final ClienteService clienteService;

    /** Listado con los valores por defecto (sin filtros, más recientes primero, página 1): para las vistas de error y edición. */
    private void cargarListado(Model model, HttpSession session) {
        cargarListado(model, null, null, null, "desc", 1, session);
    }

    private void cargarListado(Model model, String q, LocalDate desde, LocalDate hasta, String orden,
                               Integer pagina, HttpSession session) {
        Page<VentaEntity> resultado = gestionVentaService.listar(q, desde, hasta, orden, pagina);
        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", q != null ? q.trim() : null);
        filtros.put("desde", desde);
        filtros.put("hasta", hasta);
        filtros.put("orden", "asc".equals(Busqueda.ordenFecha(orden)) ? "asc" : null);
        model.addAttribute("ventas", resultado.getContent());
        model.addAttribute("pagina", resultado);
        model.addAttribute("paginaBase", Paginacion.base("/ventas", filtros));
        model.addAttribute("clientes", clienteService.listarActivos());
        model.addAttribute("metodosPago", MetodoPago.values());
        model.addAttribute("query", q);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("orden", Busqueda.ordenFecha(orden));
        model.addAttribute("responsable", etiquetaResponsable((Venta) model.getAttribute("venta"), session));
    }

    private String etiquetaResponsable(Venta venta, HttpSession session) {
        Integer idResponsable = (venta != null && venta.getIdVenta() != null)
                ? gestionVentaService.idResponsable(venta.getIdVenta())
                : null;
        if (idResponsable == null || idResponsable.equals(session.getAttribute("usuario_autenticado_id"))) {
            return "Tú";
        }
        String nombre = gestionVentaService.nombreUsuario(idResponsable);
        return nombre.isBlank() ? "—" : nombre;
    }

    @GetMapping
    public String ventas(@RequestParam(name = "q", required = false) String q,
                         @RequestParam(name = "desde", required = false) String desde,
                         @RequestParam(name = "hasta", required = false) String hasta,
                         @RequestParam(name = "orden", required = false, defaultValue = "desc") String orden,
                         @RequestParam(name = "pagina", required = false) Integer pagina,
                         HttpSession session, Model model) {
        if (!model.containsAttribute("venta")) {
            Venta venta = new Venta();
            venta.setTipoComprobante(GestionVentaService.TIPO_FACTURA);
            model.addAttribute("venta", venta);
        }
        cargarListado(model, q, Busqueda.fecha(desde), Busqueda.fecha(hasta), orden, pagina, session);
        return "ventas";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Integer id, HttpSession session, Model model) {
        Venta venta = gestionVentaService.cargarParaEditar(id);
        model.addAttribute("venta", venta);
        model.addAttribute("modalAbrir", "editar");
        model.addAttribute("ventaSinProductos", venta.getDetalles().isEmpty());
        cargarListado(model, session);
        return "ventas";
    }

    @GetMapping("/api/productos")
    @ResponseBody
    public List<ProductoVenta> buscarProductos(@RequestParam(name = "q", required = false) String q) {
        return puntoVentaService.buscarProductos(q);
    }

    @PostMapping("/guardar")
    public String guardar(@Valid @ModelAttribute("venta") Venta venta, BindingResult resultado,
                          HttpSession session, Authentication authentication,
                          Model model, RedirectAttributes redirectAttributes) {
        if (resultado.hasErrors()) {
            return volverAlFormulario(venta, session, model, "Revisa los datos ingresados en el formulario.");
        }
        try {
            VentaEntity guardada = gestionVentaService.guardar(venta, resolverUsuario(session, authentication));
            redirectAttributes.addFlashAttribute("mensaje", venta.getIdVenta() == null
                    ? "Factura " + guardada.getNumeroComprobante() + " registrada por S/ " + guardada.getTotal() + "."
                    : "Venta " + guardada.getNumeroComprobante() + " actualizada. Total: S/ " + guardada.getTotal() + ".");
            return "redirect:/ventas";
        } catch (NegocioException e) {
            return volverAlFormulario(venta, session, model, e.getMessage());
        }
    }

    private String volverAlFormulario(Venta venta, HttpSession session, Model model, String error) {
        gestionVentaService.completarDatosVista(venta);
        if (venta.getIdVenta() == null) venta.setTipoComprobante(GestionVentaService.TIPO_FACTURA);
        model.addAttribute("venta", venta);
        model.addAttribute("modalAbrir", venta.getIdVenta() == null ? "nuevo" : "editar");
        model.addAttribute("ventaSinProductos", gestionVentaService.esVentaSinProductos(venta.getIdVenta()));
        model.addAttribute("error", error);
        cargarListado(model, session);
        return "ventas";
    }

    @PostMapping("/anular/{id}")
    public String anular(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        gestionVentaService.anular(id);
        redirectAttributes.addFlashAttribute("mensaje", "Venta anulada. Sus unidades volvieron al inventario.");
        return "redirect:/ventas";
    }

    /** ID del usuario logueado: de la sesión o, si no está (remember-me), por su nombre de usuario. */
    private Integer resolverUsuario(HttpSession session, Authentication authentication) {
        if (session.getAttribute("usuario_autenticado_id") instanceof Integer id) {
            return id;
        }
        if (authentication == null) {
            throw new VentaException("No se pudo identificar al usuario de la sesión.");
        }
        return gestionVentaService.idUsuarioDe(authentication.getName());
    }
}
