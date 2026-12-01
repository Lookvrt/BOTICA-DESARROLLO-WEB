package com.example.boticadesarrolloweb.controller;

import java.util.Map;
import java.util.LinkedHashMap;
import java.time.LocalDate;
import com.example.boticadesarrolloweb.util.Paginacion;
import com.example.boticadesarrolloweb.util.Busqueda;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.CompraEntity;
import com.example.boticadesarrolloweb.model.Compra;

import com.example.boticadesarrolloweb.model.DetalleCompra;
import com.example.boticadesarrolloweb.service.CompraService;
import com.example.boticadesarrolloweb.exception.CompraException;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.service.CompraService.ProductoCompra;
import com.example.boticadesarrolloweb.service.ProveedorService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class ComprasController {

    private final CompraService compraService;
    private final ProveedorService proveedorService;

    public ComprasController(
            CompraService compraService,
            ProveedorService proveedorService) {
        this.compraService = compraService;
        this.proveedorService = proveedorService;
    }

    /** Listado con los valores por defecto (sin filtros, más recientes primero, página 1): para las vistas de error y edición. */
    private void cargarListas(Model model, HttpSession session) {
        cargarListas(model, null, null, null, "desc", 1, session);
    }

    private void cargarListas(Model model, String query, LocalDate desde, LocalDate hasta, String orden,
                              Integer pagina, HttpSession session) {
        Page<CompraEntity> resultado = compraService.listarCompras(query, desde, hasta, orden, pagina);
        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", query != null ? query.trim() : null);
        filtros.put("desde", desde);
        filtros.put("hasta", hasta);
        filtros.put("orden", "asc".equals(Busqueda.ordenFecha(orden)) ? "asc" : null);
        model.addAttribute("compras", resultado.getContent());
        model.addAttribute("pagina", resultado);
        model.addAttribute("paginaBase", Paginacion.base("/compras", filtros));
        model.addAttribute("proveedores", proveedorService.listarProveedores());
        model.addAttribute("query", query);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("orden", Busqueda.ordenFecha(orden));
        model.addAttribute("responsable", etiquetaResponsable((Compra) model.getAttribute("compra"), session));
    }

    /** "Tú" si la compra es (o será) del usuario en sesión; si no, el nombre de quien la registró. */
    private String etiquetaResponsable(Compra compra, HttpSession session) {
        Integer idResponsable = null;
        if (compra != null) {
            idResponsable = compra.getIdCompra() != null
                    ? compraService.idResponsable(compra.getIdCompra())
                    : compra.getIdUsuario();
        }
        if (idResponsable == null || idResponsable.equals(session.getAttribute("usuario_autenticado_id"))) {
            return "Tú";
        }
        String nombre = compraService.nombreUsuario(idResponsable);
        return nombre.isBlank() ? "—" : nombre;
    }

    /**
     * Listado de compras. Con ?alerta=1,2,3 (desde el módulo de Alertas) abre el modal de
     * nueva compra con esos productos precargados.
     */
    @GetMapping("/compras")
    public String compras(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "desde", required = false) String desde,
            @RequestParam(name = "hasta", required = false) String hasta,
            @RequestParam(name = "orden", required = false, defaultValue = "desc") String orden,
            @RequestParam(name = "pagina", required = false) Integer pagina,
            @RequestParam(name = "alerta", required = false) List<Integer> idsAlertaParam,
            @RequestParam(name = "todasAlertas", required = false) Boolean todasAlertas,
            @RequestParam(name = "alertaQ", required = false) String alertaQ,
            HttpSession session,
            Model model) {

        // «Comprar todo» desde Alertas: todas las alertas que coinciden con la búsqueda de esa pantalla (no solo la página)
        List<Integer> idsAlerta = Boolean.TRUE.equals(todasAlertas) ? compraService.idsAlertas(alertaQ) : idsAlertaParam;

        if (!model.containsAttribute("compra")) {
            Compra compra = new Compra();
            if (session.getAttribute("usuario_autenticado_id") instanceof Integer idUsuario) {
                compra.setIdUsuario(idUsuario);
            }
            if (idsAlerta != null && !idsAlerta.isEmpty()) {
                List<DetalleCompra> detalles = compraService.detallesDesdeAlertas(idsAlerta);
                compra.setDetalles(detalles);
                model.addAttribute("modalAbrir", "nuevo");
                if (detalles.isEmpty()) {
                    model.addAttribute("error", "Los productos seleccionados ya no están por debajo de su stock mínimo.");
                }
            }
            model.addAttribute("compra", compra);
        }

        cargarListas(model, query, Busqueda.fecha(desde), Busqueda.fecha(hasta), orden, pagina, session);

        return "compras";
    }

    @GetMapping("/compras/api/productos")
    @ResponseBody
    public List<ProductoCompra> buscarProductos(@RequestParam(name = "q", required = false) String q) {
        return compraService.buscarProductos(q);
    }

    @PostMapping("/compras/guardar")
    public String guardar(
            @Valid @ModelAttribute("compra") Compra compra, BindingResult resultado, Model model,
            RedirectAttributes redirectAttributes, HttpSession session, Authentication authentication) {

        // El responsable no viene del formulario: en una compra nueva es el usuario en sesión
        // (en una edición el servicio conserva el original).
        if (compra.getIdCompra() == null) {
            try {
                compra.setIdUsuario(resolverUsuario(session, authentication));
            } catch (NegocioException e) {
                return volverAlFormulario(compra, model, e.getMessage(), session);
            }
        }

        if (resultado.hasErrors()) {
            return volverAlFormulario(compra, model, "Revisa los datos ingresados en el formulario.", session);
        }

        try {
            CompraEntity guardada = compraService.guardarCompra(compra);
            redirectAttributes.addFlashAttribute("mensaje", compra.getIdCompra() == null
                    ? "Compra CMP-" + String.format("%03d", guardada.getIdCompra()) + " registrada: "
                    + compra.getDetalles().size() + " producto(s) ingresaron al inventario."
                    : "Compra actualizada correctamente.");
        } catch (NegocioException e) {
            return volverAlFormulario(compra, model, e.getMessage(), session);
        }

        return "redirect:/compras";
    }

    private Integer resolverUsuario(HttpSession session, Authentication authentication) {
        if (session.getAttribute("usuario_autenticado_id") instanceof Integer id) {
            return id;
        }
        if (authentication == null) {
            throw new CompraException("No se pudo identificar al usuario de la sesión.");
        }
        return compraService.idUsuarioDe(authentication.getName());
    }

    /** Vuelve a mostrar el modal con los datos ingresados (sin perder los productos agregados). */
    private String volverAlFormulario(Compra compra, Model model, String error, HttpSession session) {
        compraService.completarDatosVista(compra);
        cargarListas(model, session);
        model.addAttribute("modalAbrir", compra.getIdCompra() == null ? "nuevo" : "editar");
        model.addAttribute("compraSinProductos", compraService.esCompraSinProductos(compra.getIdCompra()));
        model.addAttribute("error", error);
        return "compras";
    }

    @GetMapping("/compras/editar/{id}")
    public String editar(@PathVariable Integer id, Model model, HttpSession session) {
        Compra compra = compraService.cargarParaEditar(id);
        model.addAttribute("compra", compra);
        model.addAttribute("modalAbrir", "editar");
        model.addAttribute("compraSinProductos", compra.getDetalles().isEmpty());
        cargarListas(model, session);
        return "compras";
    }

    @PostMapping("/compras/anular/{id}")
    public String anular(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        compraService.anularCompra(id);
        redirectAttributes.addFlashAttribute(
                "mensaje", "Compra anulada correctamente. Su stock fue retirado del inventario.");
        return "redirect:/compras";
    }

}
