package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.entity.CategoriaEntity;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.MotivoBaja;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.service.CategoriaService;
import com.example.boticadesarrolloweb.service.LoteService;
import com.example.boticadesarrolloweb.service.ProductoService;
import com.example.boticadesarrolloweb.service.UsuarioService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Controller
@RequestMapping("/inventario")
@RequiredArgsConstructor
public class InventarioController {

    private final ProductoService productoService;
    private final CategoriaService categoriaService;
    private final LoteService loteService;
    private final UsuarioService usuarioService;

    // ─────────────────────────────────────────────────────────────
    // [1] Listado principal de Inventario con filtros y métricas
    // ─────────────────────────────────────────────────────────────
    @GetMapping
    public String inventario(@RequestParam(name = "q", required = false) String query,
                             @RequestParam(name = "categoria", required = false) Integer idCategoria,
                             @RequestParam(name = "stock", required = false) String filtroStock,
                             Model model) {

        List<InventarioItemDto> items = productoService.listarInventario(query, idCategoria, filtroStock);
        List<CategoriaEntity> categorias = categoriaService.listarActivas();

        // Calcular métricas para las tarjetas de resumen
        List<InventarioItemDto> todos = productoService.listarInventario(null, null, null);
        long enStock = todos.stream().filter(i -> "NORMAL".equals(i.getEstadoStock())).count();
        long criticos = todos.stream().filter(i -> "CRITICO".equals(i.getEstadoStock())).count();
        long agotados = todos.stream().filter(i -> "AGOTADO".equals(i.getEstadoStock())).count();
        long porVencer = todos.stream().filter(InventarioItemDto::isProximoAVencer).count();

        model.addAttribute("items", items);
        model.addAttribute("categorias", categorias);
        model.addAttribute("totalProductos", todos.size());
        model.addAttribute("totalEnStock", enStock);
        model.addAttribute("totalCriticos", criticos);
        model.addAttribute("totalAgotados", agotados);
        model.addAttribute("totalPorVencer", porVencer);

        // Mantener parámetros de filtro en la vista
        model.addAttribute("query", query != null ? query : "");
        model.addAttribute("categoriaSeleccionada", idCategoria != null ? idCategoria : 0);
        model.addAttribute("stockSeleccionado", filtroStock != null ? filtroStock : "TODOS");

        return "inventario";
    }

    // ─────────────────────────────────────────────────────────────
    // [2] Guardar o Editar Producto
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Integer idProducto,
                          @RequestParam(required = false) String codigo,
                          @RequestParam String nombre,
                          @RequestParam(required = false) String principioActivo,
                          @RequestParam(required = false) String concentracion,
                          @RequestParam(required = false) String presentacion,
                          @RequestParam Integer idCategoria,
                          @RequestParam(defaultValue = "0.00") BigDecimal precioCompra,
                          @RequestParam BigDecimal precioVenta,
                          @RequestParam(defaultValue = "5") Integer stockMinimo,
                          @RequestParam(defaultValue = "0") Integer requiereReceta,
                          @RequestParam(required = false) String numeroLote,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaVencimiento,
                          @RequestParam(required = false) Integer stockInicial,
                          RedirectAttributes redirectAttributes) {

        try {
            CategoriaEntity categoria = categoriaService.buscarPorId(idCategoria)
                    .orElseThrow(() -> new IllegalArgumentException("Categoría no válida"));

            boolean esNuevo = (idProducto == null || idProducto == 0);

            if (esNuevo) {
                String codigoFinal = (codigo != null && !codigo.isBlank())
                        ? codigo.trim().toUpperCase()
                        : productoService.generarSiguienteCodigo();

                ProductoEntity nuevo = ProductoEntity.builder()
                        .codigo(codigoFinal)
                        .nombre(nombre.trim())
                        .principioActivo(principioActivo)
                        .concentracion(concentracion)
                        .presentacion(presentacion)
                        .categoria(categoria)
                        .precioCompra(precioCompra)
                        .precioVenta(precioVenta)
                        .stockMinimo(stockMinimo)
                        .requiereReceta(requiereReceta)
                        .estado(1)
                        .build();

                productoService.crear(nuevo, numeroLote, fechaVencimiento, stockInicial);
                redirectAttributes.addFlashAttribute("mensajeExito",
                        "Producto '" + nuevo.getNombre() + "' registrado correctamente con código " + nuevo.getCodigo() + ".");

            } else {
                ProductoEntity actual = productoService.buscarPorId(idProducto)
                        .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

                if (codigo != null && !codigo.isBlank()) {
                    String nuevoCodigo = codigo.trim().toUpperCase();
                    if (!nuevoCodigo.equals(actual.getCodigo())) {
                        productoService.validarCodigoDisponible(nuevoCodigo, actual.getIdProducto());
                        actual.setCodigo(nuevoCodigo);
                    }
                }

                actual.setNombre(nombre.trim());
                actual.setPrincipioActivo(principioActivo);
                actual.setConcentracion(concentracion);
                actual.setPresentacion(presentacion);
                actual.setCategoria(categoria);
                actual.setPrecioCompra(precioCompra);
                actual.setPrecioVenta(precioVenta);
                actual.setStockMinimo(stockMinimo);
                actual.setRequiereReceta(requiereReceta);

                productoService.actualizar(actual);
                redirectAttributes.addFlashAttribute("mensajeExito",
                        "Producto '" + actual.getNombre() + "' actualizado correctamente.");
            }

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensajeError", "No se pudo guardar el producto: " + e.getMessage());
        } catch (Exception e) {
            log.error("Error al guardar producto: {}", e.getMessage(), e);
            redirectAttributes.addFlashAttribute("mensajeError",
                    "No se pudo guardar el producto. Verifica los datos e intenta nuevamente.");
        }

        return "redirect:/inventario";
    }

    // ─────────────────────────────────────────────────────────────
    // [3] Agregar nuevo lote a un producto existente
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/lote/guardar")
    public String guardarLote(@RequestParam Integer idProducto,
                              @RequestParam String numeroLote,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFabricacion,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaVencimiento,
                              @RequestParam Integer cantidad,
                              @RequestParam(defaultValue = "0.00") BigDecimal precioCompra,
                              RedirectAttributes redirectAttributes) {

        try {
            ProductoEntity producto = productoService.buscarPorId(idProducto)
                    .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

            if (fechaVencimiento.isBefore(LocalDate.now())) {
                redirectAttributes.addFlashAttribute("mensajeError",
                        "La fecha de vencimiento no puede ser anterior al día de hoy.");
                return "redirect:/inventario";
            }

            LoteEntity lote = LoteEntity.builder()
                    .producto(producto)
                    .numeroLote(numeroLote.trim().toUpperCase())
                    .fechaFabricacion(fechaFabricacion != null ? fechaFabricacion : LocalDate.now())
                    .fechaVencimiento(fechaVencimiento)
                    .cantidadInicial(cantidad)
                    .stockActual(cantidad)
                    .precioCompra(precioCompra.compareTo(BigDecimal.ZERO) > 0 ? precioCompra : producto.getPrecioCompra())
                    .build();

            loteService.guardar(lote);
            redirectAttributes.addFlashAttribute("mensajeExito",
                    "Lote " + lote.getNumeroLote() + " registrado con " + cantidad + " unidades para " + producto.getNombre() + ".");

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensajeError", "No se pudo registrar el lote: " + e.getMessage());
        } catch (Exception e) {
            log.error("Error al registrar lote: {}", e.getMessage(), e);
            redirectAttributes.addFlashAttribute("mensajeError",
                    "No se pudo registrar el lote. Verifica los datos e intenta nuevamente.");
        }

        return "redirect:/inventario";
    }

    // ─────────────────────────────────────────────────────────────
    // [4] Desactivar / Eliminar Producto (Soft Delete)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable("id") Integer idProducto,
                           RedirectAttributes redirectAttributes) {
        try {
            ProductoEntity p = productoService.buscarPorId(idProducto).orElse(null);
            if (p != null) {
                productoService.eliminar(idProducto);
                redirectAttributes.addFlashAttribute("mensajeExito",
                        "Producto '" + p.getNombre() + "' retirado del inventario.");
            }
        } catch (Exception e) {
            log.error("Error al eliminar producto {}: {}", idProducto, e.getMessage());
            redirectAttributes.addFlashAttribute("mensajeError", "No se pudo eliminar el producto.");
        }
        return "redirect:/inventario";
    }

    // ─────────────────────────────────────────────────────────────
    // [5a] Endpoint JSON: Siguiente código de producto libre (MED###)
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/api/siguiente-codigo")
    @ResponseBody
    public Map<String, String> siguienteCodigo() {
        return Map.of("codigo", productoService.generarSiguienteCodigo());
    }

    // ─────────────────────────────────────────────────────────────
    // [5] Endpoint JSON: Obtener datos de producto para editar
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/api/producto/{id}")
    @ResponseBody
    public ResponseEntity<?> obtenerProductoJson(@PathVariable("id") Integer id) {
        return productoService.buscarPorId(id)
                .map(p -> {
                    Map<String, Object> data = new HashMap<>();
                    data.put("idProducto", p.getIdProducto());
                    data.put("codigo", p.getCodigo());
                    data.put("nombre", p.getNombre());
                    data.put("principioActivo", p.getPrincipioActivo());
                    data.put("concentracion", p.getConcentracion());
                    data.put("presentacion", p.getPresentacion());
                    data.put("idCategoria", p.getCategoria() != null ? p.getCategoria().getIdCategoria() : null);
                    data.put("precioCompra", p.getPrecioCompra());
                    data.put("precioVenta", p.getPrecioVenta());
                    data.put("stockMinimo", p.getStockMinimo());
                    data.put("requiereReceta", p.getRequiereReceta());
                    return ResponseEntity.ok(data);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // ─────────────────────────────────────────────────────────────
    // Dar de baja un lote vencido (deja su stock en 0 y se conserva como historial)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/lote/baja/{id}")
    public String darDeBajaLote(@PathVariable("id") Integer idLote,
                                @RequestParam("cantidad") Integer cantidad,
                                @RequestParam("motivo") String motivo,
                                HttpSession session, Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        try {
            MotivoBaja motivoBaja;
            try {
                motivoBaja = MotivoBaja.valueOf(motivo);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("El motivo de la baja no es válido.");
            }
            LoteEntity lote = loteService.darDeBaja(idLote, cantidad, motivoBaja, resolverIdUsuario(session, authentication));
            redirectAttributes.addFlashAttribute("mensajeExito",
                    "Baja registrada: " + cantidad + (cantidad == 1 ? " unidad" : " unidades") + " del lote "
                            + lote.getNumeroLote() + " (" + motivoBaja.getDescripcion() + ").");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensajeError", "No se pudo dar de baja el lote: " + e.getMessage());
        } catch (Exception e) {
            log.error("Error al dar de baja el lote {}: {}", idLote, e.getMessage(), e);
            redirectAttributes.addFlashAttribute("mensajeError", "No se pudo dar de baja el lote.");
        }
        return "redirect:/inventario";
    }

    /** Usuario que realiza la acción: el de la sesión (nunca un valor enviado por el formulario). */
    private Integer resolverIdUsuario(HttpSession session, Authentication authentication) {
        if (session.getAttribute("usuario_autenticado_id") instanceof Integer id) {
            return id;
        }
        if (authentication != null) {
            return usuarioService.buscarPorUsuario(authentication.getName())
                    .or(() -> usuarioService.buscarPorEmail(authentication.getName()))
                    .map(UsuarioEntity::getIdUsuario)
                    .orElseThrow(() -> new IllegalArgumentException("No se pudo identificar al usuario de la sesión."));
        }
        throw new IllegalArgumentException("No se pudo identificar al usuario de la sesión.");
    }

    // ─────────────────────────────────────────────────────────────
    // [6] Endpoint JSON: Obtener lotes de un producto
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/api/producto/{id}/lotes")
    @ResponseBody
    public ResponseEntity<?> obtenerLotesJson(@PathVariable("id") Integer id) {
        List<LoteEntity> lotes = loteService.listarPorProducto(id);
        LocalDate hoy = LocalDate.now();
        Map<Integer, Integer> bajas = loteService.bajasPorLote(lotes.stream().map(LoteEntity::getIdLote).toList());
        List<Map<String, Object>> lotesDto = lotes.stream().map(l -> {
            Map<String, Object> item = new HashMap<>();
            item.put("idLote", l.getIdLote());
            item.put("numeroLote", l.getNumeroLote());
            item.put("fechaFabricacion", l.getFechaFabricacion());
            item.put("fechaVencimiento", l.getFechaVencimiento());
            item.put("cantidadInicial", l.getCantidadInicial());
            item.put("stockActual", l.getStockActual());
            item.put("precioCompra", l.getPrecioCompra());
            item.put("unidadesBaja", bajas.getOrDefault(l.getIdLote(), 0));
            // El vencimiento lo calcula el servidor (zona horaria de Lima), no el navegador
            item.put("vencido", l.getFechaVencimiento() != null && l.getFechaVencimiento().isBefore(hoy));
            item.put("diasParaVencer", l.getFechaVencimiento() != null
                    ? ChronoUnit.DAYS.between(hoy, l.getFechaVencimiento()) : 0L);
            return item;
        }).toList();

        return ResponseEntity.ok(lotesDto);
    }
}
