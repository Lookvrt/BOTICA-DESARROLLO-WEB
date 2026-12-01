package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.model.InventarioItemDto;
import com.example.boticadesarrolloweb.util.FechaBotica;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

/**
 * Exportación de las alertas de stock mínimo a PDF y Excel con el nivel y las columnas que el usuario eligió en
 * «Personalizar». Exporta TODAS las alertas del nivel (no solo la página que se ve) y siempre en el orden de la tabla.
 */
@Service
@RequiredArgsConstructor
public class AlertaExportService {

    private static final DateTimeFormatter FORMATO_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Columna exportable. {@code clave} coincide con el value de los checkbox del modal de alertas.html. */
    record Columna(String clave, String titulo, Function<InventarioItemDto, Object> valor, boolean numerica, float peso) {
    }

    /** Catálogo y orden canónico de columnas (el usuario solo elige cuáles, no el orden). */
    static final List<Columna> COLUMNAS = List.of(
            new Columna("codigo", "Código", i -> i.getProducto().getCodigo(), false, 1.3f),
            new Columna("nombre", "Producto", i -> i.getProducto().getNombre(), false, 3.5f),
            new Columna("principioActivo", "P. Activo", i -> {
                String pa = i.getProducto().getPrincipioActivo();
                return (pa == null || pa.isBlank()) ? "-" : pa;
            }, false, 2.5f),
            new Columna("stock", "Stock", InventarioItemDto::getStockVendible, true, 1f),
            new Columna("minimo", "Mínimo", i -> minimo(i), true, 1f),
            new Columna("faltante", "Faltante", i -> minimo(i) - i.getStockVendible(), true, 1.2f));

    private final AlertaService alertaService;

    private static int minimo(InventarioItemDto item) {
        Integer min = item.getProducto().getStockMinimo();
        return min != null ? min : 0;
    }

    /** Columnas pedidas, en orden canónico y sin repetidos; los valores desconocidos se ignoran. Debe quedar al menos una. */
    static List<Columna> resolverColumnas(List<String> pedidas) {
        List<Columna> elegidas = pedidas == null ? List.of() : COLUMNAS.stream()
                .filter(c -> pedidas.stream().anyMatch(p -> p != null && c.clave().equalsIgnoreCase(p.trim())))
                .toList();
        if (elegidas.isEmpty()) {
            throw new NegocioException("Selecciona al menos una columna para exportar.");
        }
        return elegidas;
    }

    private static String etiquetaNivel(String nivel) {
        if (AlertaService.NIVEL_AGOTADOS.equals(nivel)) {
            return "Solo agotados";
        }
        return AlertaService.NIVEL_CRITICOS.equals(nivel) ? "Stock bajo" : "Todas las alertas";
    }

    private List<InventarioItemDto> cargar(String nivel) {
        List<InventarioItemDto> items = alertaService.listar(null, nivel);
        if (items.isEmpty()) {
            throw new NegocioException("No hay productos en alerta para exportar con esa configuración.");
        }
        return items;
    }

    // ── Excel (Apache POI) ──

    @Transactional(readOnly = true)
    public byte[] generarExcel(String nivelPedido, List<String> columnasPedidas) throws IOException {
        String nivel = AlertaService.normalizarNivel(nivelPedido);
        List<Columna> columnas = resolverColumnas(columnasPedidas);
        List<InventarioItemDto> items = cargar(nivel);

        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Alertas de stock mínimo");

            CellStyle estiloCabecera = libro.createCellStyle();
            org.apache.poi.ss.usermodel.Font negrita = libro.createFont();
            negrita.setBold(true);
            estiloCabecera.setFont(negrita);
            estiloCabecera.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            estiloCabecera.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row cabecera = hoja.createRow(0);
            for (int c = 0; c < columnas.size(); c++) {
                Cell celda = cabecera.createCell(c);
                celda.setCellValue(columnas.get(c).titulo());
                celda.setCellStyle(estiloCabecera);
                // Ancho fijo (autoSizeColumn necesita fuentes del sistema y falla en servidores sin ellas)
                hoja.setColumnWidth(c, Math.round(columnas.get(c).peso() * 9 * 256));
            }

            int fila = 1;
            for (InventarioItemDto item : items) {
                Row fil = hoja.createRow(fila++);
                for (int c = 0; c < columnas.size(); c++) {
                    Object valor = columnas.get(c).valor().apply(item);
                    Cell celda = fil.createCell(c);
                    if (valor instanceof Number n) {
                        celda.setCellValue(n.doubleValue());
                    } else {
                        celda.setCellValue(String.valueOf(valor));
                    }
                }
            }
            hoja.createFreezePane(0, 1);

            libro.write(salida);
            return salida.toByteArray();
        }
    }

    // ── PDF (OpenPDF), con el mismo estilo que el reporte de ventas ──

    @Transactional(readOnly = true)
    public byte[] generarPdf(String nivelPedido, List<String> columnasPedidas) {
        String nivel = AlertaService.normalizarNivel(nivelPedido);
        List<Columna> columnas = resolverColumnas(columnasPedidas);
        List<InventarioItemDto> items = cargar(nivel);

        Document documento = new Document(columnas.size() > 5 ? PageSize.A4.rotate() : PageSize.A4);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            PdfWriter.getInstance(documento, salida);
            documento.open();

            Paragraph titulo = new Paragraph("Alertas de Stock Mínimo - Botica Ahorro y Salud",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(25, 135, 84)));
            titulo.setAlignment(Element.ALIGN_CENTER);
            documento.add(titulo);

            Paragraph sub = new Paragraph(etiquetaNivel(nivel) + " | " + items.size() + " producto(s) | Generado: "
                    + FechaBotica.ahora().format(FORMATO_FECHA_HORA),
                    FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY));
            sub.setAlignment(Element.ALIGN_CENTER);
            sub.setSpacingAfter(12f);
            documento.add(sub);

            PdfPTable tabla = new PdfPTable(columnas.size());
            tabla.setWidthPercentage(100);
            float[] pesos = new float[columnas.size()];
            for (int c = 0; c < columnas.size(); c++) {
                pesos[c] = columnas.get(c).peso();
            }
            tabla.setWidths(pesos);
            tabla.setHeaderRows(1);

            com.lowagie.text.Font fuenteCabecera = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);
            for (Columna columna : columnas) {
                PdfPCell celda = new PdfPCell(new Phrase(columna.titulo(), fuenteCabecera));
                celda.setBackgroundColor(new Color(33, 37, 41));
                celda.setHorizontalAlignment(Element.ALIGN_CENTER);
                celda.setPadding(6f);
                tabla.addCell(celda);
            }

            com.lowagie.text.Font fuenteCelda = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            com.lowagie.text.Font fuenteFaltante = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, new Color(220, 53, 69));
            for (InventarioItemDto item : items) {
                for (Columna columna : columnas) {
                    boolean faltante = "faltante".equals(columna.clave());
                    PdfPCell celda = new PdfPCell(new Phrase(String.valueOf(columna.valor().apply(item)),
                            faltante ? fuenteFaltante : fuenteCelda));
                    celda.setPadding(5f);
                    if (columna.numerica()) {
                        celda.setHorizontalAlignment(Element.ALIGN_CENTER);
                    }
                    tabla.addCell(celda);
                }
            }
            documento.add(tabla);
            documento.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("No se pudo generar el PDF de alertas", e);
        }
        return salida.toByteArray();
    }

    /** Nombre de archivo con la fecha de la botica, p. ej. {@code alertas-stock-minimo-2026-11-30.pdf}. */
    public static String nombreArchivo(String extension) {
        return "alertas-stock-minimo-" + FechaBotica.hoy() + "." + extension;
    }
}
