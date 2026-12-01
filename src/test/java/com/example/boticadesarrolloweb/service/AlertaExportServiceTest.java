package com.example.boticadesarrolloweb.service;

import com.example.boticadesarrolloweb.entity.ProductoEntity;
import com.example.boticadesarrolloweb.exception.NegocioException;
import com.example.boticadesarrolloweb.support.DatosPrueba;
import com.example.boticadesarrolloweb.util.FechaBotica;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exportación de alertas: lo que se personaliza (nivel y columnas) es lo que sale en el archivo.
 * La BD de pruebas arranca vacía, así que las alertas del test son todas las que existen.
 */
@SpringBootTest
@Transactional
class AlertaExportServiceTest {

    @Autowired AlertaExportService exportService;
    @Autowired DatosPrueba datos;

    private ProductoEntity grande, agotado, bajo;

    private void crearAlertas() {
        grande = datos.productoConLotes("EXP-H", 10, 0, 0);    // agotado, faltante 10
        agotado = datos.productoConLotes("EXP-A", 5, 30, 0);   // agotado (solo vencido), faltante 5
        bajo = datos.productoConLotes("EXP-C", 5, 0, 3);       // stock bajo, faltante 2
    }

    private static List<String> cabecera(Sheet hoja) {
        List<String> titulos = new ArrayList<>();
        hoja.getRow(0).forEach(c -> titulos.add(c.getStringCellValue()));
        return titulos;
    }

    private static Workbook abrir(byte[] bytes) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(bytes));
    }

    @Test
    void elExcelSoloTraeLasColumnasElegidasEnOrdenCanonico() throws IOException {
        crearAlertas();

        // Orden de entrada distinto, un valor repetido y uno desconocido: se ignoran
        byte[] bytes = exportService.generarExcel("TODAS", Arrays.asList("faltante", "nombre", "nombre", "inventada"));

        try (Workbook libro = abrir(bytes)) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals(List.of("Producto", "Faltante"), cabecera(hoja));
            assertEquals(3, hoja.getLastRowNum(), "Cabecera + 3 alertas");
        }
    }

    @Test
    void elExcelTraeLosValoresEnElOrdenDeLaTablaYNumericosDondeCorresponde() throws IOException {
        crearAlertas();

        byte[] bytes = exportService.generarExcel(null, List.of("codigo", "nombre", "principioActivo", "stock", "minimo", "faltante"));

        try (Workbook libro = abrir(bytes)) {
            Sheet hoja = libro.getSheetAt(0);
            assertEquals(List.of("Código", "Producto", "P. Activo", "Stock", "Mínimo", "Faltante"), cabecera(hoja));
            Row primera = hoja.getRow(1);   // mayor faltante primero
            assertEquals(grande.getCodigo(), primera.getCell(0).getStringCellValue());
            assertEquals("-", primera.getCell(2).getStringCellValue(), "Sin principio activo se muestra «-»");
            assertEquals(CellType.NUMERIC, primera.getCell(3).getCellType());
            assertEquals(0, primera.getCell(3).getNumericCellValue());
            assertEquals(10, primera.getCell(4).getNumericCellValue());
            assertEquals(10, primera.getCell(5).getNumericCellValue());
            Row ultima = hoja.getRow(3);
            assertEquals(bajo.getCodigo(), ultima.getCell(0).getStringCellValue());
            assertEquals(3, ultima.getCell(3).getNumericCellValue());
            assertEquals(2, ultima.getCell(5).getNumericCellValue());
        }
    }

    @Test
    void elNivelFiltraLasFilasDelArchivo() throws IOException {
        crearAlertas();

        try (Workbook agotados = abrir(exportService.generarExcel("AGOTADOS", List.of("codigo")));
             Workbook criticos = abrir(exportService.generarExcel("CRITICOS", List.of("codigo")))) {
            assertEquals(2, agotados.getSheetAt(0).getLastRowNum());
            assertEquals(1, criticos.getSheetAt(0).getLastRowNum());
            assertEquals(bajo.getCodigo(), criticos.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
    }

    @Test
    void elPdfSeGeneraConCualquierCombinacionDeColumnasYNiveles() {
        crearAlertas();

        byte[] todas = exportService.generarPdf("TODAS", List.of("codigo", "nombre", "principioActivo", "stock", "minimo", "faltante"));
        byte[] pocas = exportService.generarPdf("AGOTADOS", List.of("codigo"));

        for (byte[] pdf : List.of(todas, pocas)) {
            assertTrue(pdf.length > 500);
            assertEquals("%PDF", new String(pdf, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        }
    }

    @Test
    void sinColumnasValidasSeRechazaLaExportacion() {
        crearAlertas();

        assertThrows(NegocioException.class, () -> exportService.generarExcel("TODAS", null));
        assertThrows(NegocioException.class, () -> exportService.generarExcel("TODAS", List.of()));
        assertThrows(NegocioException.class, () -> exportService.generarPdf("TODAS", List.of("inventada")));
        var ex = assertThrows(NegocioException.class, () -> exportService.generarPdf("TODAS", List.of(" ")));
        assertTrue(ex.getMessage().contains("al menos una columna"));
    }

    @Test
    void sinAlertasEnElNivelElegidoSeAvisaEnLugarDeEntregarUnArchivoVacio() {
        datos.productoConLotes("EXP-VAC", 5, 0, 0);   // solo agotados: no hay «stock bajo»

        var ex = assertThrows(NegocioException.class, () -> exportService.generarExcel("CRITICOS", List.of("codigo")));
        assertTrue(ex.getMessage().contains("No hay productos en alerta"));
        assertThrows(NegocioException.class, () -> exportService.generarPdf("CRITICOS", List.of("codigo")));
    }

    @Test
    void elNombreDeArchivoLlevaLaFechaDeLaBotica() {
        assertEquals("alertas-stock-minimo-" + FechaBotica.hoy() + ".pdf", AlertaExportService.nombreArchivo("pdf"));
        assertEquals("alertas-stock-minimo-" + FechaBotica.hoy() + ".xlsx", AlertaExportService.nombreArchivo("xlsx"));
    }
}
