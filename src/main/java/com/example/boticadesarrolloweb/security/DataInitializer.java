package com.example.boticadesarrolloweb.security;

import com.example.boticadesarrolloweb.entity.CategoriaEntity;
import com.example.boticadesarrolloweb.entity.CompraEntity;
import com.example.boticadesarrolloweb.entity.DetalleCompraEntity;
import com.example.boticadesarrolloweb.entity.LoteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.enums.EstadoCompra;
import com.example.boticadesarrolloweb.enums.Rol;
import com.example.boticadesarrolloweb.repository.CategoriaRepository;
import com.example.boticadesarrolloweb.repository.CompraRepository;
import com.example.boticadesarrolloweb.repository.DetalleCompraRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import com.example.boticadesarrolloweb.util.FechaBotica;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Inicializador de datos de prueba para asegurar que siempre haya:
 * 1. Usuario Administrador disponible.
 * 2. Categorías farmacéuticas básicas.
 * 3. Proveedores, compras iniciales y sus productos/lotes asociados.
 *
 * Solo se ejecuta con app.seed.enabled=true (definirlo en application-local.properties);
 * en producción no siembra nada ni recrea el usuario admin.
 */
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

        private static final DateTimeFormatter FORMATO_LOTE = DateTimeFormatter.ofPattern("yyMMdd");

        private final UsuarioRepository usuarioRepository;
        private final CategoriaRepository categoriaRepository;
        private final ProveedorRepository proveedorRepository;
        private final CompraRepository compraRepository;
        private final DetalleCompraRepository detalleCompraRepository;
        private final ProductoRepository productoRepository;
        private final LoteRepository loteRepository;
        private final PasswordEncoder passwordEncoder;

        @Override
        @Transactional
        public void run(String... args) {
                UsuarioEntity admin = inicializarAdmin();
                inicializarCategoriasComprasYProductos(admin);
        }

        private UsuarioEntity inicializarAdmin() {
                return usuarioRepository.findByUsuario("jadmin").orElseGet(() -> {
                        UsuarioEntity admin = UsuarioEntity.builder()
                                .usuario("jadmin")
                                .clave(passwordEncoder.encode("jadmin12345"))
                                .nombres("jwen")
                                .apellidos("Administrador")
                                .email("jwen.admin@botica.com")
                                .rol(Rol.ADMINISTRADOR)
                                .estado(1)
                                .build();

                        UsuarioEntity guardado = usuarioRepository.save(admin);
                        log.info("==================================================================");
                        log.info("👤 Usuario de prueba creado: admin / clave: admin123 (ADMINISTRADOR)");
                        log.info("==================================================================");
                        return guardado;
                });
        }

        private void inicializarCategoriasComprasYProductos(UsuarioEntity admin) {
                if (categoriaRepository.count() == 0) {
                        log.info("Inicializando categorías farmacéuticas...");

                        CategoriaEntity catAnalgesicos = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Analgésicos y Antipiréticos")
                                .descripcion("Alivio del dolor y reducción de fiebre")
                                .estado(1).build());

                        CategoriaEntity catAntibioticos = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Antibióticos")
                                .descripcion("Tratamiento de infecciones bacterianas")
                                .estado(1).build());

                        CategoriaEntity catAntiinflamatorios = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Antiinflamatorios")
                                .descripcion("Reducción de inflamación y dolores musculares/articulares")
                                .estado(1).build());

                        CategoriaEntity catAntihistaminicos = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Antihistamínicos")
                                .descripcion("Control de alergias y rinitis")
                                .estado(1).build());

                        CategoriaEntity catVitaminas = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Vitaminas y Suplementos")
                                .descripcion("Fortalecimiento inmunológico y nutricional")
                                .estado(1).build());

                        CategoriaEntity catGastro = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Gastrointestinales")
                                .descripcion("Protectores gástricos, antiácidos y digestivos")
                                .estado(1).build());

                        CategoriaEntity catCuidado = categoriaRepository.save(CategoriaEntity.builder()
                                .nombre("Cuidado Personal y Primeros Auxilios")
                                .descripcion("Antisépticos, alcohol, gasas y cuidado dérmico")
                                .estado(1).build());

                        if (productoRepository.count() == 0) {
                                log.info("Inicializando proveedores, compras iniciales y lotes de farmacia...");

                                ProveedorEntity provDrogueriaPeru = proveedorRepository.save(ProveedorEntity.builder()
                                        .razonSocial("Droguería Farmacéutica del Perú S.A.C.")
                                        .ruc("20512345671")
                                        .direccion("Av. Argentina 2450, Cercado de Lima")
                                        .telefono("014528910")
                                        .correo("ventas@drogueriaperu.com.pe")
                                        .estado(1)
                                        .build());

                                ProveedorEntity provMedicaIntegral = proveedorRepository.save(ProveedorEntity.builder()
                                        .razonSocial("Distribuidora Médica Integral S.A.C.")
                                        .ruc("20601234565")
                                        .direccion("Jr. Los Nogales 380, San Isidro, Lima")
                                        .telefono("016341290")
                                        .correo("pedidos@medicaintegral.com.pe")
                                        .estado(1)
                                        .build());

                                LocalDate fechaAbastecimiento = FechaBotica.hoy().minusMonths(2);

                                CompraEntity compra1 = compraRepository.save(CompraEntity.builder()
                                        .proveedor(provDrogueriaPeru)
                                        .usuario(admin)
                                        .fechaCompra(fechaAbastecimiento.atTime(10, 15))
                                        .tipoComprobante("FA")
                                        .numeroComprobante("F001-00001")
                                        .total(BigDecimal.ZERO)
                                        .estado(EstadoCompra.REGISTRADA)
                                        .build());

                                BigDecimal totalCompra1 = BigDecimal.ZERO;

                                // 1. Paracetamol
                                totalCompra1 = totalCompra1.add(crearProductoConCompra(
                                        compra1, fechaAbastecimiento,
                                        "MED001", "Paracetamol 500mg x100",
                                        "Paracetamol", "500 mg",
                                        "Caja x 100 tabletas", catAnalgesicos,
                                        new BigDecimal("8.50"), new BigDecimal("15.00"), 10, 0,
                                        FechaBotica.hoy().plusMonths(18), 120));

                                // 2. Amoxicilina (Requiere receta - Stock bajo para alerta)
                                totalCompra1 = totalCompra1.add(crearProductoConCompra(
                                        compra1, fechaAbastecimiento,
                                        "MED002", "Amoxicilina 500mg x20",
                                        "Amoxicilina", "500 mg",
                                        "Caja x 20 cápsulas", catAntibioticos,
                                        new BigDecimal("12.00"), new BigDecimal("22.50"), 15, 1,
                                        FechaBotica.hoy().plusMonths(8), 6));

                                // 3. Ibuprofeno 400mg
                                totalCompra1 = totalCompra1.add(crearProductoConCompra(
                                        compra1, fechaAbastecimiento,
                                        "MED003", "Ibuprofeno 400mg x50",
                                        "Ibuprofeno", "400 mg",
                                        "Caja x 50 tabletas recubiertas", catAntiinflamatorios,
                                        new BigDecimal("6.00"), new BigDecimal("12.00"), 10, 0,
                                        FechaBotica.hoy().plusMonths(24), 85));

                                // 4. Cetirizina 10mg
                                totalCompra1 = totalCompra1.add(crearProductoConCompra(
                                        compra1, fechaAbastecimiento,
                                        "MED004", "Cetirizina 10mg x30",
                                        "Cetirizina Clorhidrato", "10 mg",
                                        "Caja x 30 comprimidos", catAntihistaminicos,
                                        new BigDecimal("5.50"), new BigDecimal("11.00"), 8, 0,
                                        FechaBotica.hoy().plusMonths(14), 45));

                                compra1.setTotal(totalCompra1);
                                compraRepository.save(compra1);

                                CompraEntity compra2 = compraRepository.save(CompraEntity.builder()
                                        .proveedor(provMedicaIntegral)
                                        .usuario(admin)
                                        .fechaCompra(fechaAbastecimiento.plusDays(3).atTime(15, 40))
                                        .tipoComprobante("FA")
                                        .numeroComprobante("F001-00002")
                                        .total(BigDecimal.ZERO)
                                        .estado(EstadoCompra.REGISTRADA)
                                        .build());

                                BigDecimal totalCompra2 = BigDecimal.ZERO;

                                // 5. Omeprazol 20mg
                                totalCompra2 = totalCompra2.add(crearProductoConCompra(
                                        compra2, fechaAbastecimiento.plusDays(3),
                                        "MED005", "Omeprazol 20mg x30",
                                        "Omeprazol", "20 mg",
                                        "Caja x 30 cápsulas con microgránulos", catGastro,
                                        new BigDecimal("7.00"), new BigDecimal("14.50"), 10, 0,
                                        FechaBotica.hoy().plusMonths(16), 30));

                                // 6. Complejo B Forte
                                totalCompra2 = totalCompra2.add(crearProductoConCompra(
                                        compra2, fechaAbastecimiento.plusDays(3),
                                        "MED006", "Complejo B Forte x60",
                                        "Suplemento multivitamínico del complejo B",
                                        "Vitaminas B1, B6, B12", "Caja x 60 cápsulas", catVitaminas,
                                        new BigDecimal("18.00"), new BigDecimal("32.00"), 5, 0,
                                        FechaBotica.hoy().plusMonths(20), 25));

                                // 7. Azitromicina 500mg (Próximo a vencer para pruebas de alerta)
                                totalCompra2 = totalCompra2.add(crearProductoConCompra(
                                        compra2, fechaAbastecimiento.plusDays(3),
                                        "MED007", "Azitromicina 500mg x3",
                                        "Azitromicina", "500 mg",
                                        "Caja x 3 tabletas recubiertas", catAntibioticos,
                                        new BigDecimal("9.00"), new BigDecimal("18.00"), 5, 1,
                                        FechaBotica.hoy().plusDays(25), 14));

                                // 8. Alcohol Medicinal 70°
                                totalCompra2 = totalCompra2.add(crearProductoConCompra(
                                        compra2, fechaAbastecimiento.plusDays(3),
                                        "MED008", "Alcohol Medicinal 70° 500ml",
                                        "Etanol 70°", "70%",
                                        "Frasco x 500 ml", catCuidado,
                                        new BigDecimal("3.20"), new BigDecimal("6.50"), 12, 0,
                                        FechaBotica.hoy().plusYears(3), 60));

                                compra2.setTotal(totalCompra2);
                                compraRepository.save(compra2);

                                log.info("✅ 2 compras iniciales, 8 productos y 8 lotes inicializados correctamente.");
                        }
                }
        }

        private BigDecimal crearProductoConCompra(CompraEntity compra, LocalDate fechaFabricacion,
                                                  String codigo, String nombre,
                                                  String pActivo, String conc, String pres,
                                                  CategoriaEntity cat, BigDecimal pCompra, BigDecimal pVenta,
                                                  int stockMin, int receta,
                                                  LocalDate vencimiento, int cantidad) {

                String nroLote = "LT-" + fechaFabricacion.format(FORMATO_LOTE) + "-" + codigo;

                ProductoEntity producto = productoRepository.save(ProductoEntity.builder()
                        .codigo(codigo)
                        .nombre(nombre)
                        .principioActivo(pActivo)
                        .concentracion(conc)
                        .presentacion(pres)
                        .categoria(cat)
                        .precioCompra(pCompra)
                        .precioVenta(pVenta)
                        .stockMinimo(stockMin)
                        .requiereReceta(receta)
                        .estado(1)
                        .build());

                LoteEntity lote = loteRepository.save(LoteEntity.builder()
                        .producto(producto)
                        .numeroLote(nroLote)
                        .fechaFabricacion(fechaFabricacion)
                        .fechaVencimiento(vencimiento)
                        .cantidadInicial(cantidad)
                        .stockActual(cantidad)
                        .precioCompra(pCompra)
                        .build());

                BigDecimal subtotal = pCompra.multiply(BigDecimal.valueOf(cantidad));

                detalleCompraRepository.save(DetalleCompraEntity.builder()
                        .compra(compra)
                        .producto(producto)
                        .lote(lote)
                        .cantidad(cantidad)
                        .precioUnitario(pCompra)
                        .subtotal(subtotal)
                        .build());

                return subtotal;
        }
}
