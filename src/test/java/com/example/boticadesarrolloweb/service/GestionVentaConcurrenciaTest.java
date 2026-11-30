package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.MetodoPago;
import com.example.boticadesarrolloweb.exception.VentaException;
import com.example.boticadesarrolloweb.model.DetalleVenta;
import com.example.boticadesarrolloweb.model.Venta;
import com.example.boticadesarrolloweb.repository.ClienteRepository;
import com.example.boticadesarrolloweb.repository.DetalleVentaRepository;
import com.example.boticadesarrolloweb.repository.LoteRepository;
import com.example.boticadesarrolloweb.repository.ProductoRepository;
import com.example.boticadesarrolloweb.repository.UsuarioRepository;
import com.example.boticadesarrolloweb.repository.VentaRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Concurrencia REAL del correlativo de facturas.
 * <p>
 * <b>Sin @Transactional a propósito:</b> cada hilo hace commits de verdad, así que la restricción unique de
 * {@code numero_comprobante} y el reintento de {@link GestionVentaService#guardar} se ejercitan como en producción.
 * Como esos commits no se revierten, el test crea sus propios datos en {@link #prepararDatos()} y los borra
 * explícitamente en {@link #limpiar()} (solo los suyos, por id).
 * <p>
 * <b>Cómo se fuerza la colisión:</b> con la carrera natural, dos hilos rara vez calculan el mismo número. Aquí se
 * construye una instancia de {@link GestionVentaService} cuyo {@code VentaRepository} es un proxy que, justo después
 * de leer el último correlativo, hace esperar al hilo en un {@link Phaser} hasta que todos los hilos activos hayan
 * leído. Así todos calculan el MISMO número, solo uno puede insertarlo y el resto debe reintentar. El proxy también
 * cuenta las lecturas del correlativo: cada intento lee una vez, de modo que el reintento se verifica sin tocar
 * el código de producción (solo se amplió a visibilidad de paquete la constante {@code MAX_INTENTOS_FACTURA}).
 */
@SpringBootTest
class GestionVentaConcurrenciaTest {

    private static final String SERIE = GestionVentaService.SERIE_FACTURA;
    private static final int MAX = GestionVentaService.MAX_INTENTOS_FACTURA;

    @Autowired VentaRepository ventaRepository;
    @Autowired DetalleVentaRepository detalleVentaRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired ProductoRepository productoRepository;
    @Autowired LoteRepository loteRepository;
    @Autowired PuntoVentaService puntoVentaService;
    @Autowired BloqueoService bloqueoService;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired DatosPrueba datos;
    @Autowired EntityManager em;

    private TransactionTemplate tx;
    private UsuarioEntity admin;
    private ClienteEntity cliente;
    private ProductoEntity producto;
    private Integer idCategoria;

    @BeforeEach
    void prepararDatos() {
        tx = new TransactionTemplate(transactionManager);
        admin = datos.administrador();
        cliente = datos.cliente();
        producto = datos.productoConStock(100);
        idCategoria = producto.getCategoria().getIdCategoria();
    }

    /** Borra, en orden de dependencias, únicamente lo que creó este test. */
    @AfterEach
    void limpiar() {
        if (producto == null) {
            return;
        }
        tx.executeWithoutResult(status -> {
            borrar("DELETE FROM detalle_ventas WHERE id_venta IN (SELECT id_venta FROM ventas WHERE id_cliente = ?1)", cliente.getIdCliente());
            borrar("DELETE FROM ventas WHERE id_cliente = ?1", cliente.getIdCliente());
            borrar("DELETE FROM lotes WHERE id_producto = ?1", producto.getIdProducto());
            borrar("DELETE FROM productos WHERE id_producto = ?1", producto.getIdProducto());
            borrar("DELETE FROM categorias WHERE id_categoria = ?1", idCategoria);
            borrar("DELETE FROM clientes WHERE id_cliente = ?1", cliente.getIdCliente());
            borrar("DELETE FROM usuarios WHERE id_usuario = ?1", admin.getIdUsuario());
        });
    }

    private void borrar(String sql, Object id) {
        em.createNativeQuery(sql).setParameter(1, id).executeUpdate();
    }

    // ── Pruebas ──

    @Test
    @Timeout(120)
    void facturasSimultaneasObtienenCorrelativosUnicosYConsecutivosAunqueColisionen() throws Exception {
        int hilos = MAX - 1;   // el peor caso necesita 'hilos' intentos: debe caber en MAX_INTENTOS_FACTURA
        int base = ultimoCorrelativo();
        Phaser ronda = new Phaser(hilos);
        AtomicInteger lecturas = new AtomicInteger();

        Resultado r = ejecutarEnParalelo(hilos, servicioConLecturasSincronizadas(ronda, lecturas), ronda);

        assertTrue(r.fallos.isEmpty(), "Ninguna factura debe fallar con " + hilos + " hilos y " + MAX + " intentos: " + r.fallos);
        assertEquals(hilos, r.exitos.size());
        assertEquals(numerosEsperados(base, hilos), numerosEnBd(), "Correlativos únicos y consecutivos en la BD");
        assertEquals(numerosEsperados(base, hilos),
                r.exitos.stream().map(VentaEntity::getNumeroComprobante).sorted().toList(),
                "Cada hilo recibió un número distinto");
        assertTrue(lecturas.get() > hilos,
                "Se forzó la colisión: debe haber habido reintentos (lecturas del correlativo = " + lecturas.get() + ")");
        assertEquals(hilos, contarDetalles(), "Una línea de detalle por factura (sin duplicados por reintentos)");
        assertEquals(100 - hilos, stockTotal(), "El stock se descontó una sola vez por factura");
    }

    @Test
    @Timeout(120)
    void sinReintentosDisponiblesSeReportaElErrorYNoQuedaNadaAMedias() throws Exception {
        int hilos = MAX + 1;   // en cada ronda gana uno solo: al llegar al intento MAX queda uno sin número
        int base = ultimoCorrelativo();
        Phaser ronda = new Phaser(hilos);
        AtomicInteger lecturas = new AtomicInteger();

        Resultado r = ejecutarEnParalelo(hilos, servicioConLecturasSincronizadas(ronda, lecturas), ronda);

        assertEquals(MAX, r.exitos.size(), "Cada ronda de colisión deja pasar exactamente una factura");
        assertEquals(1, r.fallos.size());
        Throwable fallo = r.fallos.get(0);
        assertInstanceOf(VentaException.class, fallo, "Se esperaba VentaException y fue: " + fallo);
        assertEquals("No se pudo asignar el número de factura. Intenta nuevamente.", fallo.getMessage());

        assertEquals(numerosEsperados(base, MAX), numerosEnBd(), "Solo existen las facturas que sí se confirmaron");
        assertEquals(MAX, contarDetalles());
        assertEquals(100 - MAX, stockTotal(), "La factura fallida no descontó stock");

        int intentosEsperados = 0;   // rondas: hilos, hilos-1, ... 2  (un solo intento por ronda y por hilo)
        for (int participantes = hilos; participantes >= 2; participantes--) {
            intentosEsperados += participantes;
        }
        assertEquals(intentosEsperados, lecturas.get(), "Ni un intento más de MAX_INTENTOS_FACTURA");
    }

    @Test
    @Timeout(120)
    void sinForzarColisionLaCarreraNaturalTambienGeneraNumerosDistintos() throws Exception {
        int hilos = MAX - 1;
        int base = ultimoCorrelativo();
        GestionVentaService servicio = servicioCon(ventaRepository);   // sin proxy ni sincronización artificial

        Resultado r = ejecutarEnParalelo(hilos, servicio, null);

        assertTrue(r.fallos.isEmpty(), "No debe fallar ninguna factura: " + r.fallos);
        assertEquals(numerosEsperados(base, hilos), numerosEnBd());
        assertEquals(100 - hilos, stockTotal());
    }

    // ── Infraestructura ──

    private record Resultado(List<VentaEntity> exitos, List<Throwable> fallos) {
    }

    /**
     * Lanza {@code hilos} facturas a la vez (todos esperan en un {@link CountDownLatch} y salen juntos).
     * Al terminar, cada hilo se da de baja de la {@code ronda} para no bloquear a los que aún reintentan.
     */
    private Resultado ejecutarEnParalelo(int hilos, GestionVentaService servicio, Phaser ronda) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<VentaEntity>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                Callable<VentaEntity> tarea = () -> {
                    try {
                        listos.countDown();
                        salida.await();
                        return servicio.guardar(factura(), admin.getIdUsuario());
                    } finally {
                        if (ronda != null) {
                            ronda.arriveAndDeregister();
                        }
                    }
                };
                futuros.add(pool.submit(tarea));
            }
            assertTrue(listos.await(20, TimeUnit.SECONDS), "Los hilos no arrancaron");
            salida.countDown();

            List<VentaEntity> exitos = new ArrayList<>();
            List<Throwable> fallos = new ArrayList<>();
            for (Future<VentaEntity> f : futuros) {
                try {
                    exitos.add(f.get(60, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    fallos.add(e.getCause());
                } catch (TimeoutException e) {
                    fail("Un hilo no terminó a tiempo (posible bloqueo)");
                }
            }
            return new Resultado(exitos, fallos);
        } finally {
            pool.shutdownNow();
        }
    }

    private Venta factura() {
        return Venta.builder()
                .idCliente(cliente.getIdCliente())
                .metodoPago(MetodoPago.EFECTIVO)
                .detalles(new ArrayList<>(List.of(DetalleVenta.builder().idProducto(producto.getIdProducto()).cantidad(1).build())))
                .build();
    }

    /**
     * Servicio real con un VentaRepository envuelto: tras leer el último correlativo cuenta la lectura y espera
     * a que todos los hilos activos de la ronda hayan leído, para que calculen el mismo número.
     */
    private GestionVentaService servicioConLecturasSincronizadas(Phaser ronda, AtomicInteger lecturas) {
        VentaRepository espia = (VentaRepository) Proxy.newProxyInstance(
                VentaRepository.class.getClassLoader(), new Class<?>[]{VentaRepository.class},
                (proxy, metodo, args) -> {
                    Object resultado;
                    try {
                        resultado = metodo.invoke(ventaRepository, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    if ("ultimoNumeroDeSerie".equals(metodo.getName())) {
                        lecturas.incrementAndGet();
                        esperarALosDemas(ronda);
                    }
                    return resultado;
                });
        return servicioCon(espia);
    }

    private static void esperarALosDemas(Phaser ronda) {
        int fase = ronda.arrive();
        try {
            ronda.awaitAdvanceInterruptibly(fase, 30, TimeUnit.SECONDS);
        } catch (InterruptedException | TimeoutException e) {
            throw new IllegalStateException("La ronda de lectura del correlativo no se completó", e);
        }
    }

    /** El orden de los argumentos es el de los campos de GestionVentaService (constructor de Lombok). */
    private GestionVentaService servicioCon(VentaRepository repositorioDeVentas) {
        return new GestionVentaService(repositorioDeVentas, detalleVentaRepository, clienteRepository,
                usuarioRepository, productoRepository, loteRepository, puntoVentaService,
                transactionManager, bloqueoService);
    }

    // ── Lecturas de verificación (siempre contra la BD, no contra lo que devolvieron los hilos) ──

    private int ultimoCorrelativo() {
        return ventaRepository.ultimoNumeroDeSerie(SERIE)
                .map(n -> Integer.parseInt(n.substring(SERIE.length())))
                .orElse(0);
    }

    private static List<String> numerosEsperados(int base, int cantidad) {
        List<String> numeros = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            numeros.add(String.format("%s%08d", SERIE, base + i));
        }
        return numeros;
    }

    @SuppressWarnings("unchecked")
    private List<String> numerosEnBd() {
        return tx.execute(status -> (List<String>) em.createNativeQuery(
                        "SELECT numero_comprobante FROM ventas WHERE id_cliente = ?1 ORDER BY numero_comprobante")
                .setParameter(1, cliente.getIdCliente()).getResultList());
    }

    private int contarDetalles() {
        return tx.execute(status -> ((Number) em.createNativeQuery(
                        "SELECT COUNT(*) FROM detalle_ventas dv JOIN ventas v ON v.id_venta = dv.id_venta WHERE v.id_cliente = ?1")
                .setParameter(1, cliente.getIdCliente()).getSingleResult()).intValue());
    }

    private int stockTotal() {
        return loteRepository.sumStockByProductoId(producto.getIdProducto());
    }
}