package com.example.boticadesarrolloweb.support;

import com.example.boticadesarrolloweb.entity.CategoriaEntity;
import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.Rol;
import com.example.boticadesarrolloweb.repository.CategoriaRepository;
import com.example.boticadesarrolloweb.repository.ClienteRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import com.example.boticadesarrolloweb.util.FechaBotica;
import com.example.boticadesarrolloweb.validation.RucValido;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Datos de prueba propios: la BD de pruebas arranca vacía (sin admin, categorías ni productos), así que
 * cada test crea con esta clase exactamente lo que necesita. Todos los códigos, RUC, usuarios y correos
 * son únicos, de modo que los tests no chocan entre sí ni con datos que hayan quedado de otra prueba.
 * <p>
 * Los métodos solo guardan con los repositorios: dentro de un test {@code @Transactional} todo se revierte
 * solo; en un test sin transacción (concurrencia) quien lo use debe limpiar lo que creó.
 */
@Component
public class DatosPrueba {

    private static final AtomicLong SECUENCIA = new AtomicLong(ThreadLocalRandom.current().nextLong(1_000_000L));

    private final UsuarioRepository usuarios;
    private final CategoriaRepository categorias;
    private final ProveedorRepository proveedores;
    private final ClienteRepository clientes;
    private final ProductoRepository productos;
    private final LoteRepository lotes;

    public DatosPrueba(UsuarioRepository usuarios, CategoriaRepository categorias, ProveedorRepository proveedores,
                       ClienteRepository clientes, ProductoRepository productos, LoteRepository lotes) {
        this.usuarios = usuarios;
        this.categorias = categorias;
        this.proveedores = proveedores;
        this.clientes = clientes;
        this.productos = productos;
        this.lotes = lotes;
    }

    /** Texto corto y único (base 36) para armar códigos, nombres y correos. */
    public static String sufijo() {
        return Long.toString(SECUENCIA.incrementAndGet(), 36).toUpperCase(Locale.ROOT);
    }

    /** RUC ficticio válido (prefijo 20 + 8 dígitos únicos + dígito verificador). */
    public static String rucValido() {
        String base = String.format("20%08d", SECUENCIA.incrementAndGet() % 100_000_000L);
        return base + RucValido.Validador.calcularDigitoVerificador(base);
    }

    // ── Personas y organizaciones ──

    /** Usuario activo con el rol dado. Para MockMvc: {@code user(u.getUsuario()).roles(...)}. */
    public UsuarioEntity usuario(Rol rol) {
        String sx = sufijo();
        return usuarios.save(UsuarioEntity.builder()
                .usuario("tu" + sx)
                .nombres("Usuario")
                .apellidos("Prueba " + sx)
                .email("tu" + sx.toLowerCase(Locale.ROOT) + "@botica-test.local")
                .clave("{noop}prueba")
                .rol(rol)
                .estado(1)
                .build());
    }

    public UsuarioEntity administrador() {
        return usuario(Rol.ADMINISTRADOR);
    }

    public ProveedorEntity proveedor() {
        return proveedores.save(ProveedorEntity.builder()
                .razonSocial("Proveedor de prueba " + sufijo())
                .ruc(rucValido())
                .estado(1)
                .build());
    }

    public ClienteEntity cliente() {
        return clientes.save(ClienteEntity.builder()
                .ruc(rucValido())
                .razonSocial("Cliente de prueba " + sufijo())
                .estado(1)
                .build());
    }

    // ── Inventario ──

    public CategoriaEntity categoria() {
        return categorias.save(CategoriaEntity.builder()
                .nombre("Categoría de prueba " + sufijo())
                .estado(1)
                .build());
    }

    /** Producto activo (precio de venta S/ 2.00) sin lotes, en una categoría activa nueva. */
    public ProductoEntity producto(int stockMinimo) {
        String sx = sufijo();
        return productos.save(ProductoEntity.builder()
                .codigo("T" + sx)
                .nombre("Producto de prueba " + sx)
                .presentacion("Caja x 10")
                .categoria(categoria())
                .precioCompra(new BigDecimal("1.00"))
                .precioVenta(new BigDecimal("2.00"))
                .stockMinimo(stockMinimo)
                .build());
    }

    /** Lote del producto con {@code unidades} en stock y fabricación de hace dos años. */
    public LoteEntity lote(ProductoEntity producto, String prefijo, LocalDate vencimiento, int unidades) {
        return lotes.save(LoteEntity.builder()
                .producto(producto)
                .numeroLote(prefijo + "-" + producto.getIdProducto() + "-" + sufijo())
                .fechaFabricacion(FechaBotica.hoy().minusYears(2))
                .fechaVencimiento(vencimiento)
                .cantidadInicial(unidades)
                .stockActual(unidades)
                .precioCompra(BigDecimal.ONE)
                .build());
    }

    /**
     * Producto con hasta dos lotes: uno vencido (con {@code vencidas} unidades) y uno vigente (con
     * {@code vigentes}). {@code etiqueta} solo se usa en el nombre, para reconocerlo en las vistas.
     */
    public ProductoEntity productoConLotes(String etiqueta, int stockMinimo, int vencidas, int vigentes) {
        ProductoEntity p = productos.save(ProductoEntity.builder()
                .codigo("T" + sufijo())
                .nombre("TEST STOCK VENDIBLE " + etiqueta)
                .categoria(categoria())
                .precioCompra(new BigDecimal("1.00"))
                .precioVenta(new BigDecimal("2.00"))
                .stockMinimo(stockMinimo)
                .build());
        if (vencidas > 0) {
            lote(p, "VENC", FechaBotica.hoy().minusDays(10), vencidas);
        }
        if (vigentes > 0) {
            lote(p, "VIG", FechaBotica.hoy().plusYears(1), vigentes);
        }
        return p;
    }

    /** Producto con un solo lote vigente de {@code unidades}, listo para venderse (fuera de alertas). */
    public ProductoEntity productoConStock(int unidades) {
        ProductoEntity p = producto(1);
        lote(p, "STK", FechaBotica.hoy().plusYears(1), unidades);
        return p;
    }
}