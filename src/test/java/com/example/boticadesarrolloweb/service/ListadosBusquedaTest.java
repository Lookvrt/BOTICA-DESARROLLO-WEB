package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ClienteEntity;
import com.example.boticadesarrolloweb.entity.CompraEntity;
import com.example.boticadesarrolloweb.entity.ProveedorEntity;
import com.example.boticadesarrolloweb.entity.UsuarioEntity;
import com.example.boticadesarrolloweb.entity.VentaEntity;
import com.example.boticadesarrolloweb.enums.EstadoCompra;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.repository.ClienteRepository;
import com.example.boticadesarrolloweb.repository.CompraRepository;
import com.example.boticadesarrolloweb.repository.ProveedorRepository;
import com.example.boticadesarrolloweb.repository.VentaRepository;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Búsqueda (sin espacios, sin distinguir mayúsculas, «Público general»), filtro por fechas y orden por fecha de
 * Clientes, Ventas y Compras. La BD de pruebas arranca vacía: cada test crea sus datos con DatosPrueba.
 * Se evita deliberadamente probar tildes: dependen de la collation del servidor MySQL.
 */
@SpringBootTest
@Transactional
class ListadosBusquedaTest {

    @Autowired ClienteService clienteService;
    @Autowired GestionVentaService gestionVentaService;
    @Autowired CompraService compraService;
    @Autowired ClienteRepository clienteRepository;
    @Autowired ProveedorRepository proveedorRepository;
    @Autowired VentaRepository ventaRepository;
    @Autowired CompraRepository compraRepository;
    @Autowired DatosPrueba datos;

    private UsuarioEntity admin;

    @BeforeEach
    void crearUsuario() {
        admin = datos.administrador();
    }

    // ── Auxiliares ──

    private ClienteEntity cliente(String razonSocial) {
        ClienteEntity c = datos.cliente();
        c.setRazonSocial(razonSocial);
        return clienteRepository.save(c);
    }

    private VentaEntity venta(ClienteEntity cliente, LocalDateTime fecha) {
        return ventaRepository.save(VentaEntity.builder()
                .usuario(admin)
                .cliente(cliente)
                .fechaVenta(fecha)
                .tipoComprobante(cliente == null ? "BOLETA" : "FACTURA")
                .numeroComprobante("T-" + DatosPrueba.sufijo())
                .build());
    }

    private CompraEntity compra(ProveedorEntity proveedor, LocalDateTime fecha, EstadoCompra estado) {
        return compraRepository.save(CompraEntity.builder()
                .proveedor(proveedor)
                .usuario(admin)
                .fechaCompra(fecha)
                .estado(estado)
                .build());
    }

    private ProveedorEntity proveedor(String razonSocial) {
        ProveedorEntity p = datos.proveedor();
        p.setRazonSocial(razonSocial);
        return proveedorRepository.save(p);
    }

    private static Set<Integer> idsVentas(Page<VentaEntity> p) {
        return p.getContent().stream().map(VentaEntity::getIdVenta).collect(java.util.stream.Collectors.toSet());
    }

    private static Set<Integer> idsCompras(Page<CompraEntity> p) {
        return p.getContent().stream().map(CompraEntity::getIdCompra).collect(java.util.stream.Collectors.toSet());
    }

    // ── Clientes ──

    @Test
    void clientesBuscaSinImportarEspaciosNiMayusculas() {
        ClienteEntity c = cliente("Botica   Central  Norte");
        cliente("Farmacia del Sur");

        for (String q : List.of("botica central norte", "BOTICACENTRAL", "  central   nor ", "BoTiCa")) {
            Page<ClienteEntity> r = clienteService.listar(q, "asc", 1);
            assertEquals(1, r.getTotalElements(), "No encontró con: «" + q + "»");
            assertEquals(c.getIdCliente(), r.getContent().get(0).getIdCliente());
        }
    }

    @Test
    void clientesBuscaPorRucAunqueSeEscribaConEspacios() {
        ClienteEntity c = cliente("Cliente Con Ruc");
        String ruc = c.getRuc();
        String conEspacios = ruc.substring(0, 2) + " " + ruc.substring(2, 6) + " " + ruc.substring(6);

        assertEquals(c.getIdCliente(), clienteService.listar(conEspacios, "asc", 1).getContent().get(0).getIdCliente());
        assertEquals(1, clienteService.listar(ruc.substring(2, 8), "asc", 1).getTotalElements());
    }

    @Test
    void clientesLosComodinesDeLikeSeTratanComoTexto() {
        cliente("Botica Normal");
        cliente("Descuento 100% Real");

        assertEquals(1, clienteService.listar("100%", "asc", 1).getTotalElements());
        assertEquals(1, clienteService.listar("%", "asc", 1).getTotalElements(),
                "«%» es un carácter literal: solo el cliente que lo contiene, no «todos»");
        assertEquals(0, clienteService.listar("_", "asc", 1).getTotalElements());
    }

    @Test
    void clientesSePaginanYMantienenElOrden() {
        for (int i = 0; i < 12; i++) {
            cliente("Cliente Paginado " + (char) ('A' + i));
        }
        Page<ClienteEntity> asc1 = clienteService.listar("paginado", "asc", 1);
        Page<ClienteEntity> asc2 = clienteService.listar("paginado", "asc", 2);
        Page<ClienteEntity> desc1 = clienteService.listar("paginado", "desc", 1);

        assertEquals(12, asc1.getTotalElements());
        assertEquals(10, asc1.getNumberOfElements());
        assertEquals(2, asc2.getNumberOfElements());
        assertEquals("Cliente Paginado A", asc1.getContent().get(0).getRazonSocial());
        assertEquals("Cliente Paginado L", desc1.getContent().get(0).getRazonSocial());
    }

    // ── Ventas ──

    @Test
    void ventasBuscaPorClienteYPorRucSinImportarEspaciosNiMayusculas() {
        ClienteEntity buscado = cliente("Droguería   Los  Andes");
        ClienteEntity otro = cliente("Farmacia Del Sur");
        VentaEntity v1 = venta(buscado, FechaBotica.ahora());
        venta(otro, FechaBotica.ahora());
        venta(null, FechaBotica.ahora());

        assertEquals(Set.of(v1.getIdVenta()), idsVentas(gestionVentaService.listar("DROGUER", null, null, "desc", 1)));
        assertEquals(Set.of(v1.getIdVenta()), idsVentas(gestionVentaService.listar("los andes", null, null, "desc", 1)));
        assertEquals(Set.of(v1.getIdVenta()), idsVentas(gestionVentaService.listar("los   ANDES", null, null, "desc", 1)));
        String ruc = buscado.getRuc();
        assertEquals(Set.of(v1.getIdVenta()), idsVentas(gestionVentaService.listar(
                ruc.substring(0, 3) + " " + ruc.substring(3), null, null, "desc", 1)));
    }

    @Test
    void ventasLaBusquedaSeLimitaAClienteYRucNoAlNumeroDeComprobante() {
        ClienteEntity c = cliente("Cliente Normal");
        VentaEntity v = venta(c, FechaBotica.ahora());

        assertEquals(0, gestionVentaService.listar(v.getNumeroComprobante(), null, null, "desc", 1).getTotalElements());
    }

    @Test
    void ventasPublicoGeneralMuestraSoloLasBoletasSinCliente() {
        ClienteEntity c = cliente("Cliente Con Factura");
        VentaEntity factura = venta(c, FechaBotica.ahora());
        VentaEntity boleta1 = venta(null, FechaBotica.ahora());
        VentaEntity boleta2 = venta(null, FechaBotica.ahora().minusHours(2));

        for (String q : List.of("Público general", "PUBLICO GENERAL", "  publico   general ", "publico", "públ")) {
            Page<VentaEntity> r = gestionVentaService.listar(q, null, null, "desc", 1);
            assertEquals(Set.of(boleta1.getIdVenta(), boleta2.getIdVenta()), idsVentas(r), "Con: «" + q + "»");
            assertFalse(idsVentas(r).contains(factura.getIdVenta()));
        }
        assertEquals(3, gestionVentaService.listar(null, null, null, "desc", 1).getTotalElements(),
                "Sin búsqueda aparecen todas");
    }

    @Test
    void ventasPublicoGeneralSeUneALosClientesCuyoNombreCoincide() {
        // «publicorpgeneralsac» contiene «publico»: esa venta también es un resultado legítimo de la búsqueda
        ClienteEntity c = cliente("Publicorp General Sac");
        VentaEntity deCliente = venta(c, FechaBotica.ahora());
        VentaEntity boleta = venta(null, FechaBotica.ahora());
        venta(cliente("Farmacia Ajena"), FechaBotica.ahora());

        assertEquals(Set.of(deCliente.getIdVenta(), boleta.getIdVenta()),
                idsVentas(gestionVentaService.listar("publico", null, null, "desc", 1)));
    }

    @Test
    void ventasElRangoDeFechasEsInclusivoEnAmbosExtremos() {
        LocalDate dia = FechaBotica.hoy().minusDays(5);
        VentaEntity inicioDelDia = venta(null, dia.atStartOfDay());
        VentaEntity finDelDia = venta(null, dia.atTime(23, 59, 59));
        VentaEntity ayer = venta(null, dia.minusDays(1).atTime(23, 59, 59));
        VentaEntity maniana = venta(null, dia.plusDays(1).atStartOfDay());

        assertEquals(Set.of(inicioDelDia.getIdVenta(), finDelDia.getIdVenta()),
                idsVentas(gestionVentaService.listar(null, dia, dia, "desc", 1)));
        assertEquals(Set.of(inicioDelDia.getIdVenta(), finDelDia.getIdVenta(), maniana.getIdVenta()),
                idsVentas(gestionVentaService.listar(null, dia, null, "desc", 1)), "Solo «Desde»");
        assertEquals(Set.of(inicioDelDia.getIdVenta(), finDelDia.getIdVenta(), ayer.getIdVenta()),
                idsVentas(gestionVentaService.listar(null, null, dia, "desc", 1)), "Solo «Hasta»");
    }

    @Test
    void ventasLasFechasSeCombinanConLaBusqueda() {
        ClienteEntity c = cliente("Cliente Fechado");
        LocalDate dia = FechaBotica.hoy().minusDays(3);
        VentaEntity dentro = venta(c, dia.atTime(10, 0));
        venta(c, dia.minusDays(10).atTime(10, 0));
        venta(null, dia.atTime(10, 0));

        assertEquals(Set.of(dentro.getIdVenta()), idsVentas(gestionVentaService.listar("fechado", dia, dia, "desc", 1)));
    }

    @Test
    void ventasOrdenaPorFechaMasRecientesPrimeroPorDefecto() {
        LocalDate dia = FechaBotica.hoy().minusDays(8);
        VentaEntity antigua = venta(null, dia.atTime(8, 0));
        VentaEntity media = venta(null, dia.atTime(12, 0));
        VentaEntity reciente = venta(null, dia.atTime(18, 0));
        List<Integer> descendente = List.of(reciente.getIdVenta(), media.getIdVenta(), antigua.getIdVenta());

        List<Integer> desc = gestionVentaService.listar("publico", dia, dia, "desc", 1).getContent().stream().map(VentaEntity::getIdVenta).toList();
        List<Integer> porDefecto = gestionVentaService.listar("publico", dia, dia, null, 1).getContent().stream().map(VentaEntity::getIdVenta).toList();
        List<Integer> asc = gestionVentaService.listar("publico", dia, dia, "asc", 1).getContent().stream().map(VentaEntity::getIdVenta).toList();

        assertEquals(descendente, desc);
        assertEquals(descendente, porDefecto);
        assertEquals(descendente.reversed(), asc);
    }

    @Test
    void ventasConElMismoInstanteSeDesempatanPorId() {
        LocalDateTime instante = FechaBotica.hoy().minusDays(2).atTime(9, 0);
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            ids.add(venta(null, instante).getIdVenta());
        }
        List<Integer> todas = new ArrayList<>();
        gestionVentaService.listar("publico", null, null, "desc", 1).forEach(v -> todas.add(v.getIdVenta()));
        gestionVentaService.listar("publico", null, null, "desc", 2).forEach(v -> todas.add(v.getIdVenta()));

        assertEquals(12, Set.copyOf(todas).size(), "Sin repetidos entre páginas");
        assertEquals(ids.reversed(), todas, "Mismo instante: el id más alto primero");
    }

    @Test
    void ventasUnRangoInvertidoSeRechaza() {
        LocalDate hoy = FechaBotica.hoy();
        var ex = assertThrows(NegocioException.class,
                () -> gestionVentaService.listar(null, hoy, hoy.minusDays(1), "desc", 1));
        assertTrue(ex.getMessage().contains("Desde"));
    }

    @Test
    void ventasSePaginanConElFiltroAplicado() {
        for (int i = 0; i < 23; i++) {
            venta(null, FechaBotica.ahora());
        }
        ClienteEntity otro = cliente("Otro Cliente");
        venta(otro, FechaBotica.ahora());

        Page<VentaEntity> p3 = gestionVentaService.listar("publico general", null, null, "desc", 3);
        assertEquals(23, p3.getTotalElements());
        assertEquals(3, p3.getNumberOfElements());
        assertEquals(2, gestionVentaService.listar("publico general", null, null, "desc", 99).getNumber(),
                "Página fuera de rango: la última");
    }

    // ── Compras ──

    @Test
    void comprasBuscaPorProveedorSinImportarEspaciosNiMayusculas() {
        ProveedorEntity buscado = proveedor("Distribuidora   Andina  Sur");
        ProveedorEntity otro = proveedor("Laboratorios Norte");
        CompraEntity c1 = compra(buscado, FechaBotica.ahora(), EstadoCompra.REGISTRADA);
        compra(otro, FechaBotica.ahora(), EstadoCompra.REGISTRADA);

        for (String q : List.of("distribuidora andina sur", "DISTRIBUIDORAANDINA", "  andina   SUR ")) {
            assertEquals(Set.of(c1.getIdCompra()),
                    idsCompras(compraService.listarCompras(q, null, null, "desc", 1)), "Con: «" + q + "»");
        }
    }

    @Test
    void comprasNoBuscaPorComprobanteYNoMuestraLasAnuladas() {
        ProveedorEntity p = proveedor("Proveedor Unico");
        CompraEntity registrada = compra(p, FechaBotica.ahora(), EstadoCompra.REGISTRADA);
        registrada.setNumeroComprobante("FAC-777");
        compraRepository.save(registrada);
        compra(p, FechaBotica.ahora(), EstadoCompra.ANULADA);

        assertEquals(0, compraService.listarCompras("FAC-777", null, null, "desc", 1).getTotalElements());
        assertEquals(Set.of(registrada.getIdCompra()),
                idsCompras(compraService.listarCompras("unico", null, null, "desc", 1)));
    }

    @Test
    void comprasElRangoDeFechasEsInclusivoYElOrdenPorFechaFunciona() {
        ProveedorEntity p = proveedor("Proveedor Fechas");
        LocalDate dia = FechaBotica.hoy().minusDays(4);
        CompraEntity ayer = compra(p, dia.minusDays(1).atTime(23, 59, 59), EstadoCompra.REGISTRADA);
        CompraEntity manana = compra(p, dia.atTime(8, 0), EstadoCompra.REGISTRADA);
        CompraEntity tarde = compra(p, dia.atTime(23, 59, 59), EstadoCompra.REGISTRADA);
        CompraEntity despues = compra(p, dia.plusDays(1).atStartOfDay(), EstadoCompra.REGISTRADA);

        Page<CompraEntity> desc = compraService.listarCompras("fechas", dia, dia, "desc", 1);
        Page<CompraEntity> asc = compraService.listarCompras("fechas", dia, dia, "asc", 1);

        assertEquals(List.of(tarde.getIdCompra(), manana.getIdCompra()),
                desc.getContent().stream().map(CompraEntity::getIdCompra).toList());
        assertEquals(List.of(manana.getIdCompra(), tarde.getIdCompra()),
                asc.getContent().stream().map(CompraEntity::getIdCompra).toList());
        assertEquals(4, compraService.listarCompras("fechas", null, null, "desc", 1).getTotalElements());
        assertFalse(idsCompras(desc).contains(ayer.getIdCompra()) || idsCompras(desc).contains(despues.getIdCompra()));
    }

    @Test
    void comprasUnRangoInvertidoSeRechazaYSePagina() {
        LocalDate hoy = FechaBotica.hoy();
        assertThrows(NegocioException.class, () -> compraService.listarCompras(null, hoy, hoy.minusDays(1), "desc", 1));

        ProveedorEntity p = proveedor("Proveedor Paginado");
        for (int i = 0; i < 12; i++) {
            compra(p, FechaBotica.ahora(), EstadoCompra.REGISTRADA);
        }
        Page<CompraEntity> p2 = compraService.listarCompras("paginado", null, null, "desc", 2);
        assertEquals(12, p2.getTotalElements());
        assertEquals(2, p2.getNumberOfElements());
    }
}
