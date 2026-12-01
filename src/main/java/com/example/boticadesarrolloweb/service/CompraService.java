package com.example.boticadesarrolloweb.service;

import java.time.LocalDateTime;
import com.example.boticadesarrolloweb.util.Paginacion;
import com.example.boticadesarrolloweb.util.Busqueda;
import org.springframework.data.domain.Page;
import com.example.boticadesarrolloweb.entity.*;
import com.example.boticadesarrolloweb.enums.EstadoCompra;
import com.example.boticadesarrolloweb.model.Compra;
import com.example.boticadesarrolloweb.model.DetalleCompra;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.repository.*;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.boticadesarrolloweb.exception.CompraException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class CompraService {

    private static final DateTimeFormatter FORMATO_LOTE = DateTimeFormatter.ofPattern("yyMMdd");

    private final CompraRepository compraRepository;
    private final DetalleCompraRepository detalleCompraRepository;
    private final DetalleVentaRepository detalleVentaRepository;
    private final ProveedorRepository proveedorRepository;
    private final UsuarioRepository usuarioRepository;
    private final ProductoRepository productoRepository;
    private final LoteRepository loteRepository;
    private final AlertaService alertaService;
    private final BloqueoService bloqueoService;
    private final BajaLoteRepository bajaLoteRepository;

    public CompraService(
            CompraRepository compraRepository,
            DetalleCompraRepository detalleCompraRepository,
            DetalleVentaRepository detalleVentaRepository,
            ProveedorRepository proveedorRepository,
            UsuarioRepository usuarioRepository,
            ProductoRepository productoRepository,
            LoteRepository loteRepository,
            AlertaService alertaService,
            BloqueoService bloqueoService,
            BajaLoteRepository bajaLoteRepository) {
        this.compraRepository = compraRepository;
        this.detalleCompraRepository = detalleCompraRepository;
        this.detalleVentaRepository = detalleVentaRepository;
        this.proveedorRepository = proveedorRepository;
        this.usuarioRepository = usuarioRepository;
        this.productoRepository = productoRepository;
        this.loteRepository = loteRepository;
        this.alertaService = alertaService;
        this.bloqueoService = bloqueoService;
        this.bajaLoteRepository = bajaLoteRepository;
    }

    /** Resultado del buscador de productos del modal de compra. */
    public record ProductoCompra(Integer idProducto, String codigo, String nombre, String presentacion,
                                 BigDecimal precioCompra, Integer stockVendible, Integer stockMinimo) {
    }

    /** Ids de todas las alertas de stock mínimo (opcionalmente filtradas por la búsqueda de Alertas): «Comprar todo». */
    @Transactional(readOnly = true)
    public List<Integer> idsAlertas(String busqueda) {
        return alertaService.listarIds(busqueda, null);
    }

    /** Compras registradas, paginadas: por proveedor (sin espacios ni mayúsculas) y rango de fechas inclusivo. */
    @Transactional(readOnly = true)
    public Page<CompraEntity> listarCompras(String query, LocalDate desde, LocalDate hasta, String orden, Integer pagina) {
        Busqueda.validarRango(desde, hasta);
        String patron = Busqueda.patron(query);
        LocalDateTime inicio = Busqueda.inicio(desde);
        LocalDateTime finExclusivo = Busqueda.finExclusivo(hasta);
        String ordenFecha = Busqueda.ordenFecha(orden);
        return Paginacion.consultar(pagina, pageable -> compraRepository.buscarPaginado(
                patron, EstadoCompra.REGISTRADA, inicio, finExclusivo, ordenFecha, pageable));
    }

    /** Id del usuario autenticado (por su nombre de usuario o correo), para registrar quién hace la compra. */
    @Transactional(readOnly = true)
    public Integer idUsuarioDe(String nombreAutenticacion) {
        return usuarioRepository.findByUsuario(nombreAutenticacion)
                .or(() -> usuarioRepository.findByEmail(nombreAutenticacion))
                .map(UsuarioEntity::getIdUsuario)
                .orElseThrow(() -> new CompraException("No se pudo identificar al usuario de la sesión."));
    }

    /** Id del usuario que registró la compra (null si no existe), para mostrar el responsable en el formulario. */
    @Transactional(readOnly = true)
    public Integer idResponsable(Integer idCompra) {
        return compraRepository.findById(idCompra)
                .map(CompraEntity::getUsuario)
                .map(UsuarioEntity::getIdUsuario)
                .orElse(null);
    }

    /** Nombre completo de un usuario (cadena vacía si no existe). */
    @Transactional(readOnly = true)
    public String nombreUsuario(Integer idUsuario) {
        if (idUsuario == null) {
            return "";
        }
        return usuarioRepository.findById(idUsuario)
                .map(u -> (u.getNombres() + " " + u.getApellidos()).trim())
                .orElse("");
    }

    @Transactional(readOnly = true)
    public CompraEntity buscarPorId(Integer id) {
        return compraRepository.findById(id)
                .orElseThrow(() ->
                        new CompraException("Compra no encontrada"));
    }

    public List<ProveedorEntity> listarProveedores() {
        return proveedorRepository.buscarYOrdenarPorRazonSocial(null, "asc");
    }

    public List<UsuarioEntity> listarUsuarios() {
        return usuarioRepository.buscarYOrdenarPorNombre(null, "asc");
    }

    @Transactional(readOnly = true)
    public List<ProductoCompra> buscarProductos(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        List<ProductoEntity> productos = productoRepository.buscarParaVenta(q.trim(), PageRequest.of(0, 20));
        Map<Integer, Integer> stock = loteRepository.stockVendiblePorProducto(
                productos.stream().map(ProductoEntity::getIdProducto).toList(), FechaBotica.hoy());
        return productos.stream()
                .map(p -> new ProductoCompra(p.getIdProducto(), p.getCodigo(), p.getNombre(), p.getPresentacion(),
                        p.getPrecioCompra(), stock.getOrDefault(p.getIdProducto(), 0), p.getStockMinimo()))
                .toList();
    }

    /**
     * Líneas de compra precargadas para los productos en alerta indicados.
     * Cantidad sugerida = (2 × stock mínimo) − stock actual, que siempre supera el stock mínimo;
     * la cantidad mínima permitida es stock mínimo + 1.
     */
    @Transactional(readOnly = true)
    public List<DetalleCompra> detallesDesdeAlertas(Collection<Integer> idsProducto) {
        Set<Integer> ids = new HashSet<>(idsProducto);
        List<DetalleCompra> detalles = new ArrayList<>();
        for (InventarioItemDto item : alertaService.listarProductosBajoStockMinimo()) {
            ProductoEntity p = item.getProducto();
            if (!ids.contains(p.getIdProducto())) continue;
            int minimo = p.getStockMinimo() != null ? p.getStockMinimo() : 0;
            detalles.add(DetalleCompra.builder()
                    .idProducto(p.getIdProducto())
                    .codigoProducto(p.getCodigo())
                    .nombreProducto(p.getNombre())
                    .stockVendible(item.getStockVendible())
                    .stockMinimo(minimo)
                    .cantidadMinima(minimo + 1)
                    .cantidad(2 * minimo - item.getStockVendible())
                    .precioUnitario(p.getPrecioCompra())
                    .build());
        }
        return detalles;
    }

    /** Vuelve a completar los datos de apoyo de la vista (nombre, stock...) tras un error de validación. */
    @Transactional(readOnly = true)
    public void completarDatosVista(Compra compra) {
        if (compra.getDetalles() == null) return;
        compra.getDetalles().removeIf(d -> d == null || d.getIdProducto() == null);
        for (DetalleCompra d : compra.getDetalles()) {
            productoRepository.findById(d.getIdProducto()).ifPresent(p -> {
                d.setCodigoProducto(p.getCodigo());
                d.setNombreProducto(p.getNombre());
                d.setStockMinimo(p.getStockMinimo());
                d.setStockVendible(loteRepository.sumStockVendible(p.getIdProducto(), FechaBotica.hoy()));
            });
            if (d.getIdDetalleCompra() != null) {
                detalleCompraRepository.findById(d.getIdDetalleCompra())
                        .ifPresent(det -> d.setCantidadVendida(vendidas(det.getLote())));
            }
        }
    }

    @Transactional
    public CompraEntity guardarCompra(Compra compra) {
        if (compra.getIdCompra() != null) {
            return actualizarCompra(compra);
        }

        List<DetalleCompra> detalles = compra.getDetalles() == null ? List.of()
                : compra.getDetalles().stream().filter(d -> d != null && d.getIdProducto() != null).toList();
        if (detalles.isEmpty()) {
            throw new CompraException("Agrega al menos un producto a la compra.");
        }

        CompraEntity entidad = new CompraEntity();
        entidad.setEstado(EstadoCompra.REGISTRADA);
        asignarCabecera(entidad, compra);
        entidad.setTotal(BigDecimal.ZERO);
        entidad = compraRepository.save(entidad);

        Set<Integer> productosVistos = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (DetalleCompra d : detalles) {
            total = total.add(crearLinea(entidad, d, productosVistos));
        }

        entidad.setTotal(total);
        return entidad;
    }

    /** Crea el lote y el detalle de una línea nueva de compra. Devuelve su subtotal. */
    private BigDecimal crearLinea(CompraEntity compra, DetalleCompra d, Set<Integer> productosVistos) {
        ProductoEntity producto = productoRepository.findById(d.getIdProducto())
                .orElseThrow(() -> new CompraException("Uno de los productos ya no existe o fue eliminado."));
        if (producto.getEstado() == null || producto.getEstado() != 1) {
            throw new CompraException("El producto \"" + producto.getNombre() + "\" está dado de baja y no se puede comprar.");
        }
        LocalDate hoy = FechaBotica.hoy();

        if (!productosVistos.add(producto.getIdProducto())) {
            throw new CompraException("El producto \"" + producto.getNombre() + "\" está repetido en la compra.");
        }
        if (d.getCantidadMinima() != null && d.getCantidad() < d.getCantidadMinima()) {
            throw new CompraException("La cantidad de \"" + producto.getNombre()
                    + "\" debe ser mayor a su stock mínimo (" + (d.getCantidadMinima() - 1) + ").");
        }
        if (!d.getFechaVencimiento().isAfter(hoy)) {
            throw new CompraException("La fecha de vencimiento de \"" + producto.getNombre() + "\" debe ser posterior a hoy.");
        }

        LoteEntity lote = loteRepository.save(LoteEntity.builder()
                .producto(producto)
                .numeroLote(resolverNumeroLote(producto, d.getNumeroLote(), hoy))
                .fechaFabricacion(hoy)
                .fechaVencimiento(d.getFechaVencimiento())
                .cantidadInicial(d.getCantidad())
                .stockActual(d.getCantidad())
                .precioCompra(d.getPrecioUnitario())
                .build());

        BigDecimal subtotal = d.getPrecioUnitario().multiply(BigDecimal.valueOf(d.getCantidad()));
        detalleCompraRepository.save(DetalleCompraEntity.builder()
                .compra(compra)
                .producto(producto)
                .lote(lote)
                .cantidad(d.getCantidad())
                .precioUnitario(d.getPrecioUnitario())
                .subtotal(subtotal)
                .build());
        return subtotal;
    }

    /** true si la compra es antigua (registrada antes de que las compras tuvieran productos). */
    @Transactional(readOnly = true)
    public boolean esCompraSinProductos(Integer idCompra) {
        return idCompra != null && !detalleCompraRepository.existsByCompraIdCompra(idCompra);
    }

    /** Carga una compra con sus productos para el modal de edición. */
    @Transactional(readOnly = true)
    public Compra cargarParaEditar(Integer id) {
        CompraEntity entidad = buscarPorId(id);
        if (entidad.getEstado() == EstadoCompra.ANULADA) {
            throw new CompraException("No se puede editar una compra anulada.");
        }
        List<DetalleCompra> detalles = new ArrayList<>();
        for (DetalleCompraEntity d : detalleCompraRepository.findByCompraConLote(id)) {
            ProductoEntity p = d.getProducto();
            LoteEntity lote = d.getLote();
            detalles.add(DetalleCompra.builder()
                    .idDetalleCompra(d.getIdDetalleCompra())
                    .idProducto(p.getIdProducto())
                    .idLote(lote.getIdLote())
                    .codigoProducto(p.getCodigo())
                    .nombreProducto(p.getNombre())
                    .stockVendible(loteRepository.sumStockVendible(p.getIdProducto(), FechaBotica.hoy()))
                    .stockMinimo(p.getStockMinimo())
                    .cantidad(d.getCantidad())
                    .precioUnitario(d.getPrecioUnitario())
                    .numeroLote(lote.getNumeroLote())
                    .fechaVencimiento(lote.getFechaVencimiento())
                    .cantidadVendida(vendidas(lote))
                    .build());
        }
        return Compra.builder()
                .idCompra(entidad.getIdCompra())
                .idProveedor(entidad.getProveedor() != null ? entidad.getProveedor().getIdProveedor() : null)
                .idUsuario(entidad.getUsuario() != null ? entidad.getUsuario().getIdUsuario() : null)
                .fechaCompra(entidad.getFechaCompra())
                .tipoComprobante(entidad.getTipoComprobante())
                .numeroComprobante(entidad.getNumeroComprobante())
                .total(entidad.getTotal())
                .estado(entidad.getEstado())
                .detalles(detalles)
                .build();
    }

    /** Unidades que ya salieron del lote (por venta o por baja). Es lo que se descuenta al editar la compra. */
    private int vendidas(LoteEntity lote) {
        return Math.max(0, lote.getCantidadInicial() - lote.getStockActual());
    }

    /** Texto exacto de lo que salió de un lote, p. ej. "3 unidades vendidas y 2 dadas de baja". */
    private String salidasDelLote(LoteEntity lote) {
        int vendidas = detalleVentaRepository.sumCantidadVendidaByLote(lote.getIdLote());
        int bajas = bajaLoteRepository.sumCantidadByLote(lote.getIdLote());
        List<String> partes = new ArrayList<>();
        if (vendidas > 0) {
            partes.add(vendidas + (vendidas == 1 ? " unidad vendida" : " unidades vendidas"));
        }
        if (bajas > 0) {
            partes.add(bajas + (bajas == 1 ? " unidad dada de baja" : " unidades dadas de baja"));
        }
        if (partes.isEmpty()) {
            int salidas = vendidas(lote);
            return salidas + (salidas == 1 ? " unidad" : " unidades");
        }
        return String.join(" y ", partes);
    }

    /**
     * Edición de una compra: cabecera + productos. Ajusta el inventario:
     * - línea existente: el lote pasa a la nueva cantidad (sin bajar de lo ya vendido);
     * - línea quitada: su lote se retira del inventario (solo si no tiene ventas);
     * - línea nueva: crea un lote nuevo, igual que al registrar.
     * Las compras antiguas sin productos pueden seguir guardándose solo con su total manual.
     */
    private CompraEntity actualizarCompra(Compra compra) {
        CompraEntity entidad = buscarPorId(compra.getIdCompra());
        bloqueoService.bloquear(entidad);
        if (entidad.getEstado() == EstadoCompra.ANULADA) {
            throw new CompraException("No se puede editar una compra anulada.");
        }
        // El responsable es quien registró la compra: no se reasigna desde el formulario
        if (entidad.getUsuario() != null) {
            compra.setIdUsuario(entidad.getUsuario().getIdUsuario());
        }
        asignarCabecera(entidad, compra);

        Map<Integer, DetalleCompraEntity> existentes = new HashMap<>();
        detalleCompraRepository.findByCompraConLote(entidad.getIdCompra())
                .forEach(d -> existentes.put(d.getIdDetalleCompra(), d));
        // Bloquear y recargar los lotes antes de calcular lo vendido y ajustar su stock
        bloqueoService.bloquearLotes(existentes.values().stream().map(DetalleCompraEntity::getLote).toList());

        List<DetalleCompra> enviados = compra.getDetalles() == null ? List.of()
                : compra.getDetalles().stream().filter(d -> d != null && d.getIdProducto() != null).toList();

        if (enviados.isEmpty()) {
            if (!existentes.isEmpty()) {
                throw new CompraException("La compra debe tener al menos un producto. Si quieres dejarla sin efecto, anúlala.");
            }
            if (compra.getTotal() == null || compra.getTotal().signum() <= 0) {
                throw new CompraException("Ingresa el monto total o agrega productos a la compra.");
            }
            entidad.setTotal(compra.getTotal()); // compra antigua sin productos
            return compraRepository.save(entidad);
        }

        // 1. Líneas quitadas: retirar su stock (solo si no se vendió nada del lote)
        Set<Integer> idsEnviados = new HashSet<>();
        enviados.forEach(d -> {
            if (d.getIdDetalleCompra() != null) idsEnviados.add(d.getIdDetalleCompra());
        });
        for (DetalleCompraEntity d : existentes.values()) {
            if (idsEnviados.contains(d.getIdDetalleCompra())) continue;
            LoteEntity lote = d.getLote();
            if (vendidas(lote) > 0) {
                throw new CompraException("No se puede quitar \"" + d.getProducto().getNombre()
                        + "\": del lote " + lote.getNumeroLote() + " ya salieron " + salidasDelLote(lote) + ".");
            }
            detalleCompraRepository.delete(d);
            if (detalleVentaRepository.existsByLoteIdLote(lote.getIdLote())) {
                lote.setStockActual(0);
                lote.setCantidadInicial(0);
            } else {
                loteRepository.delete(lote);
            }
        }
        detalleCompraRepository.flush();

        // 2. Líneas existentes modificadas y líneas nuevas
        Set<Integer> productosVistos = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        LocalDate hoy = FechaBotica.hoy();

        for (DetalleCompra d : enviados) {
            if (d.getIdDetalleCompra() == null) {
                total = total.add(crearLinea(entidad, d, productosVistos));
                continue;
            }
            DetalleCompraEntity det = existentes.get(d.getIdDetalleCompra());
            if (det == null) {
                throw new CompraException("Uno de los productos no pertenece a esta compra. Recarga la página.");
            }
            ProductoEntity producto = det.getProducto(); // el producto de una línea existente no cambia
            if (!productosVistos.add(producto.getIdProducto())) {
                throw new CompraException("El producto \"" + producto.getNombre() + "\" está repetido en la compra.");
            }

            LoteEntity lote = det.getLote();
            int vendidas = vendidas(lote);
            if (d.getCantidad() < vendidas) {
                throw new CompraException("La cantidad de \"" + producto.getNombre() + "\" no puede ser menor a "
                        + vendidas + ": del lote " + lote.getNumeroLote() + " ya salieron " + salidasDelLote(lote) + ".");
            }
            if (!d.getFechaVencimiento().equals(lote.getFechaVencimiento()) && !d.getFechaVencimiento().isAfter(hoy)) {
                throw new CompraException("La fecha de vencimiento de \"" + producto.getNombre() + "\" debe ser posterior a hoy.");
            }
            String nuevoLote = d.getNumeroLote() == null ? "" : d.getNumeroLote().trim();
            if (!nuevoLote.isEmpty() && !nuevoLote.equalsIgnoreCase(lote.getNumeroLote())) {
                if (loteRepository.existsByProductoIdProductoAndNumeroLoteIgnoreCase(producto.getIdProducto(), nuevoLote)) {
                    throw new CompraException("El lote \"" + nuevoLote + "\" ya existe para \"" + producto.getNombre() + "\".");
                }
                lote.setNumeroLote(nuevoLote);
            }

            lote.setCantidadInicial(d.getCantidad());
            lote.setStockActual(d.getCantidad() - vendidas);
            lote.setPrecioCompra(d.getPrecioUnitario());
            lote.setFechaVencimiento(d.getFechaVencimiento());

            BigDecimal subtotal = d.getPrecioUnitario().multiply(BigDecimal.valueOf(d.getCantidad()));
            det.setCantidad(d.getCantidad());
            det.setPrecioUnitario(d.getPrecioUnitario());
            det.setSubtotal(subtotal);
            total = total.add(subtotal);
        }

        entidad.setTotal(total);
        return compraRepository.save(entidad);
    }

    private void asignarCabecera(CompraEntity entidad, Compra compra) {
        ProveedorEntity proveedor = proveedorRepository.findById(compra.getIdProveedor())
                .orElseThrow(() -> new CompraException("Proveedor no encontrado."));
        boolean mismoProveedorHistorico = entidad.getIdCompra() != null
                && entidad.getProveedor() != null
                && entidad.getProveedor().getIdProveedor().equals(proveedor.getIdProveedor());
        if (!mismoProveedorHistorico && (proveedor.getEstado() == null || proveedor.getEstado() != 1)) {
            throw new CompraException("El proveedor seleccionado está inactivo.");
        }
        UsuarioEntity usuario = usuarioRepository.findById(compra.getIdUsuario())
                .orElseThrow(() -> new CompraException("Usuario no encontrado."));
        entidad.setProveedor(proveedor);
        entidad.setUsuario(usuario);
        entidad.setTipoComprobante(compra.getTipoComprobante());
        entidad.setNumeroComprobante(compra.getNumeroComprobante());
    }

    /** Usa el número de lote indicado (debe ser único por producto) o genera uno: LT-yyMMdd-CODIGO[-n]. */
    private String resolverNumeroLote(ProductoEntity producto, String indicado, LocalDate hoy) {
        Integer id = producto.getIdProducto();
        if (indicado != null && !indicado.isBlank()) {
            String lote = indicado.trim();
            if (loteRepository.existsByProductoIdProductoAndNumeroLoteIgnoreCase(id, lote)) {
                throw new CompraException("El lote \"" + lote + "\" ya existe para \"" + producto.getNombre() + "\".");
            }
            return lote;
        }
        String base = "LT-" + hoy.format(FORMATO_LOTE) + "-" + producto.getCodigo();
        String lote = base;
        for (int n = 2; loteRepository.existsByProductoIdProductoAndNumeroLoteIgnoreCase(id, lote); n++) {
            lote = base + "-" + n;
        }
        return lote;
    }

    /**
     * Anula la compra y retira del inventario el stock que ingresó.
     * No se permite si ya se vendió parte de algún lote de la compra.
     */
    @Transactional
    public void anularCompra(Integer id) {
        CompraEntity compra = compraRepository.findById(id).orElseThrow(() -> new CompraException("La compra no existe."));
        bloqueoService.bloquear(compra);

        if (compra.getEstado() == EstadoCompra.ANULADA) {
            throw new CompraException("La compra ya está anulada.");
        }

        List<DetalleCompraEntity> detalles = detalleCompraRepository.findByCompraConLote(id);
        for (DetalleCompraEntity d : detalles) {
            LoteEntity lote = d.getLote();
            if (lote.getStockActual() < d.getCantidad()) {
                throw new CompraException("No se pudo anular la compra: del lote " + lote.getNumeroLote() + " (" + d.getProducto().getNombre()
                        + ") ya salieron " + salidasDelLote(lote) + ".");
            }
        }
        for (DetalleCompraEntity d : detalles) {
            LoteEntity lote = d.getLote();
            lote.setStockActual(lote.getStockActual() - d.getCantidad());
        }

        compra.setEstado(EstadoCompra.ANULADA);
        compraRepository.save(compra);
    }
}
