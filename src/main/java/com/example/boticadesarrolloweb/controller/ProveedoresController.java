package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.model.Proveedor;
import com.example.boticadesarrolloweb.service.ProveedorService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.util.Paginacion;
import org.springframework.data.domain.Page;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
public class ProveedoresController {

    private final ProveedorService proveedorService;

    public ProveedoresController(ProveedorService proveedorService) {
        this.proveedorService = proveedorService;
    }

    @GetMapping("/proveedores")
    public String proveedores(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "orden", required = false, defaultValue = "asc") String orden,
            @RequestParam(name = "pagina", required = false) Integer pagina,
            Model model) {
        if (!model.containsAttribute("proveedor")) {
            model.addAttribute("proveedor", new Proveedor());
        }
        cargarListado(model, query, orden, pagina);
        return "proveedores";
    }

    @PostMapping("/proveedores/guardar")
    public String guardar(
            @Valid @ModelAttribute("proveedor") Proveedor proveedor,
            BindingResult resultado,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (resultado.hasErrors()) {
            return volverAlFormulario(proveedor, model, "Revisa los datos ingresados en el formulario.");
        }

        try {
            proveedorService.guardarProveedor(proveedor);
            redirectAttributes.addFlashAttribute(
                    "mensaje", proveedor.getIdProveedor() == null
                            ? "Proveedor registrado correctamente."
                            : "Proveedor actualizado correctamente.");
        } catch (NegocioException e) {
            resultado.rejectValue("ruc", "duplicate.proveedor.ruc", e.getMessage());
            return volverAlFormulario(proveedor, model, e.getMessage());
        }

        return "redirect:/proveedores";
    }

    @GetMapping("/proveedores/editar/{id}")
    public String editarProveedor(
            @PathVariable Integer id,
            Model model) {

        ProveedorEntity entidad = proveedorService.buscarPorId(id);

        Proveedor proveedor = Proveedor.builder()
                .idProveedor(entidad.getIdProveedor())
                .razonSocial(entidad.getRazonSocial())
                .ruc(entidad.getRuc())
                .telefono(entidad.getTelefono())
                .correo(entidad.getCorreo())
                .direccion(entidad.getDireccion())
                .estado(entidad.getEstado())
                .build();

        model.addAttribute("proveedor", proveedor);
        model.addAttribute("modalAbrir", "editar");
        cargarListado(model, null, "asc", 1);

        return "proveedores";
    }

    @PostMapping("/proveedores/eliminar/{id}")
    public String eliminar(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        boolean eliminado = proveedorService.eliminarProveedor(id);
        redirectAttributes.addFlashAttribute("mensaje", eliminado
                ? "Proveedor eliminado correctamente."
                : "El proveedor tiene compras registradas, así que se desactivó en lugar de eliminarse.");
        return "redirect:/proveedores";
    }

    /** Página de proveedores y el prefijo de sus enlaces (conserva búsqueda y orden). */
    private void cargarListado(Model model, String query, String orden, Integer pagina) {
        Page<ProveedorEntity> resultado = proveedorService.paginar(query, orden, pagina);
        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", query != null ? query.trim() : null);
        filtros.put("orden", "desc".equals(orden) ? "desc" : null);
        model.addAttribute("proveedores", resultado.getContent());
        model.addAttribute("pagina", resultado);
        model.addAttribute("paginaBase", Paginacion.base("/proveedores", filtros));
        model.addAttribute("query", query);
        model.addAttribute("orden", orden);
    }

    private String volverAlFormulario(Proveedor proveedor, Model model, String error) {
        model.addAttribute("modalAbrir", proveedor.getIdProveedor() == null ? "nuevo" : "editar");
        model.addAttribute("error", error);
        cargarListado(model, null, "asc", 1);
        return "proveedores";
    }
}