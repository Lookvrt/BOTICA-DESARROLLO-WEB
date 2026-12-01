package com.example.boticadesarrolloweb.controller;

import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.service.AlertaExportService;
import com.example.boticadesarrolloweb.service.AlertaService;
import com.example.boticadesarrolloweb.util.Paginacion;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Módulo de alertas de stock mínimo: listado paginado con búsqueda en el servidor y exportación a PDF/Excel con
 * el nivel y las columnas elegidos en «Personalizar» (la exportación no depende de la búsqueda de la pantalla).
 */
@Controller
@RequiredArgsConstructor
public class AlertasController {

    private static final MediaType EXCEL =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AlertaService alertaService;
    private final AlertaExportService alertaExportService;

    @GetMapping("/alertas")
    public String alertas(@RequestParam(name = "q", required = false) String query,
                          @RequestParam(name = "pagina", required = false) Integer pagina,
                          Model model) {
        Page<InventarioItemDto> resultado = alertaService.paginar(query, pagina);

        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("q", query != null ? query.trim() : null);

        model.addAttribute("items", resultado.getContent());
        model.addAttribute("pagina", resultado);
        model.addAttribute("paginaBase", Paginacion.base("/alertas", filtros));
        model.addAttribute("query", query != null ? query : "");
        model.addAttribute("totalAlertas", resultado.getTotalElements());
        // La exportación no depende de la búsqueda: se habilita si existe alguna alerta
        model.addAttribute("hayAlertas", alertaService.contar(null, null) > 0);
        return "alertas";
    }

    @GetMapping("/alertas/exportar/excel")
    public ResponseEntity<byte[]> exportarExcel(@RequestParam(name = "nivel", required = false) String nivel,
                                                @RequestParam(name = "cols", required = false) List<String> cols)
            throws IOException {
        byte[] contenido = alertaExportService.generarExcel(nivel, cols);
        return descarga(contenido, EXCEL, AlertaExportService.nombreArchivo("xlsx"));
    }

    @GetMapping("/alertas/exportar/pdf")
    public ResponseEntity<byte[]> exportarPdf(@RequestParam(name = "nivel", required = false) String nivel,
                                              @RequestParam(name = "cols", required = false) List<String> cols) {
        byte[] contenido = alertaExportService.generarPdf(nivel, cols);
        return descarga(contenido, MediaType.APPLICATION_PDF, AlertaExportService.nombreArchivo("pdf"));
    }

    private static ResponseEntity<byte[]> descarga(byte[] contenido, MediaType tipo, String nombreArchivo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nombreArchivo, StandardCharsets.UTF_8).build().toString())
                .contentType(tipo)
                .body(contenido);
    }
}