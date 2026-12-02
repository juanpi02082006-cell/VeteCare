package com.Vetecare.app.util;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

/**
 * Ayudantes de formato para generar archivos: tabla → Excel, tabla → PDF, carnet PDF y código QR.
 * No contienen reglas de negocio: los controladores arman las filas y aquí solo se les da formato
 * (ver docs/adr/ADR-005-paquete-util.md).
 */
public final class Documentos {

    private static final Color AZUL_OSCURO = new Color(15, 39, 66);
    private static final Color DORADO = new Color(201, 162, 39);
    private static final Color GRIS_LINEA = new Color(225, 232, 240);
    private static final Color FONDO_ALTERNO = new Color(246, 249, 252);
    private static final Color GRIS_TEXTO = new Color(102, 118, 138);
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Documentos() {
    }

    // ------------------------------------------------------------------ Excel (Apache POI)

    /** Una hoja con encabezado y filas. Los números quedan como números para poder sumar en Excel. */
    public static byte[] excel(String nombreHoja, List<String> encabezados, List<List<Object>> filas) {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet(nombreHoja);

            Font negrita = libro.createFont();
            negrita.setBold(true);
            negrita.setColor(IndexedColors.WHITE.getIndex());
            CellStyle estiloEncabezado = libro.createCellStyle();
            estiloEncabezado.setFont(negrita);
            estiloEncabezado.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            estiloEncabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            int[] anchos = new int[encabezados.size()];
            Row filaEncabezado = hoja.createRow(0);
            for (int c = 0; c < encabezados.size(); c++) {
                Cell celda = filaEncabezado.createCell(c);
                celda.setCellValue(encabezados.get(c));
                celda.setCellStyle(estiloEncabezado);
                anchos[c] = encabezados.get(c).length();
            }

            for (int f = 0; f < filas.size(); f++) {
                Row fila = hoja.createRow(f + 1);
                List<Object> valores = filas.get(f);
                for (int c = 0; c < valores.size(); c++) {
                    Object valor = valores.get(c);
                    Cell celda = fila.createCell(c);
                    if (valor instanceof Number numero) {
                        celda.setCellValue(numero.doubleValue());
                    } else {
                        celda.setCellValue(valor == null ? "" : valor.toString());
                    }
                    anchos[c] = Math.max(anchos[c], valor == null ? 0 : valor.toString().length());
                }
            }

            // Ancho por contenido, sin autoSizeColumn (que depende de las fuentes del servidor)
            for (int c = 0; c < anchos.length; c++) {
                hoja.setColumnWidth(c, Math.min(60, anchos[c] + 3) * 256);
            }
            hoja.createFreezePane(0, 1);

            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el Excel", e);
        }
    }

    // ------------------------------------------------------------------ PDF (OpenPDF)

    /** Reporte PDF horizontal con título, subtítulo y una tabla. */
    public static byte[] pdfTabla(String titulo, String subtitulo, List<String> encabezados, List<List<Object>> filas) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        PdfWriter.getInstance(documento, salida);
        documento.open();

        encabezado(documento, titulo, subtitulo);
        documento.add(tabla(encabezados, filas));
        documento.add(pie());

        documento.close();
        return salida.toByteArray();
    }

    /**
     * Carnet de vacunación: datos de la mascota y QR arriba, tabla de vacunas abajo.
     *
     * @param datos    pares etiqueta → valor de la mascota, en orden
     * @param qrPng    imagen PNG del código QR
     * @param textoQr  texto corto bajo el QR
     */
    public static byte[] pdfCarnet(String titulo, Map<String, String> datos, byte[] qrPng, String textoQr,
            List<String> encabezadosVacunas, List<List<Object>> vacunas) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter.getInstance(documento, salida);
        documento.open();

        encabezado(documento, "Carnet de vacunación", titulo);

        PdfPTable ficha = new PdfPTable(new float[] { 3, 1.4f });
        ficha.setWidthPercentage(100);
        ficha.setSpacingAfter(18);

        PdfPCell celdaDatos = new PdfPCell();
        celdaDatos.setBorder(Rectangle.NO_BORDER);
        datos.forEach((etiqueta, valor) -> {
            Paragraph p = new Paragraph();
            p.add(new Phrase(etiqueta + ": ", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, AZUL_OSCURO)));
            p.add(new Phrase(valor == null ? "—" : valor, FontFactory.getFont(FontFactory.HELVETICA, 10)));
            p.setSpacingAfter(4);
            celdaDatos.addElement(p);
        });
        ficha.addCell(celdaDatos);

        PdfPCell celdaQr = new PdfPCell();
        celdaQr.setBorder(Rectangle.NO_BORDER);
        celdaQr.setHorizontalAlignment(Element.ALIGN_CENTER);
        try {
            Image qr = Image.getInstance(qrPng);
            qr.scaleToFit(120, 120);
            qr.setAlignment(Element.ALIGN_CENTER);
            celdaQr.addElement(qr);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo insertar el QR", e);
        }
        Paragraph leyenda = new Paragraph(textoQr, FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS_TEXTO));
        leyenda.setAlignment(Element.ALIGN_CENTER);
        celdaQr.addElement(leyenda);
        ficha.addCell(celdaQr);
        documento.add(ficha);

        Paragraph subtitulo = new Paragraph("Vacunas aplicadas", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, AZUL_OSCURO));
        subtitulo.setSpacingAfter(8);
        documento.add(subtitulo);
        if (vacunas.isEmpty()) {
            documento.add(new Paragraph("Sin vacunas registradas.", FontFactory.getFont(FontFactory.HELVETICA, 10, GRIS_TEXTO)));
        } else {
            documento.add(tabla(encabezadosVacunas, vacunas));
        }
        documento.add(pie());

        documento.close();
        return salida.toByteArray();
    }

    private static void encabezado(Document documento, String titulo, String subtitulo) {
        Paragraph marca = new Paragraph("VETCARE SANTANDER", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, DORADO));
        documento.add(marca);
        Paragraph p = new Paragraph(titulo, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, AZUL_OSCURO));
        documento.add(p);
        Paragraph sub = new Paragraph(subtitulo, FontFactory.getFont(FontFactory.HELVETICA, 10, GRIS_TEXTO));
        sub.setSpacingAfter(16);
        documento.add(sub);
    }

    private static PdfPTable tabla(List<String> encabezados, List<List<Object>> filas) {
        PdfPTable tabla = new PdfPTable(encabezados.size());
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        for (String titulo : encabezados) {
            PdfPCell celda = new PdfPCell(new Phrase(titulo, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
            celda.setBackgroundColor(AZUL_OSCURO);
            celda.setBorderColor(AZUL_OSCURO);
            celda.setPadding(6);
            tabla.addCell(celda);
        }
        for (int f = 0; f < filas.size(); f++) {
            for (Object valor : filas.get(f)) {
                PdfPCell celda = new PdfPCell(new Phrase(valor == null ? "" : valor.toString(),
                        FontFactory.getFont(FontFactory.HELVETICA, 9)));
                celda.setPadding(5);
                celda.setBorderColor(GRIS_LINEA);
                if (f % 2 == 1) {
                    celda.setBackgroundColor(FONDO_ALTERNO);
                }
                tabla.addCell(celda);
            }
        }
        if (filas.isEmpty()) {
            PdfPCell vacio = new PdfPCell(new Phrase("Sin registros", FontFactory.getFont(FontFactory.HELVETICA, 9, GRIS_TEXTO)));
            vacio.setColspan(encabezados.size());
            vacio.setPadding(8);
            vacio.setBorderColor(GRIS_LINEA);
            tabla.addCell(vacio);
        }
        return tabla;
    }

    private static Paragraph pie() {
        Paragraph pie = new Paragraph("Generado el " + LocalDateTime.now().format(GENERADO) + " · Datos ficticios con fines académicos",
                FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS_TEXTO));
        pie.setSpacingBefore(14);
        return pie;
    }

    // ------------------------------------------------------------------ Código QR (ZXing)

    /** Imagen PNG cuadrada con el código QR del texto (normalmente una URL). */
    public static byte[] qrPng(String texto, int tamano) {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            BitMatrix matriz = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, tamano, tamano,
                    Map.of(EncodeHintType.MARGIN, 1));
            MatrixToImageWriter.writeToStream(matriz, "PNG", salida);
            return salida.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("No se pudo generar el código QR", e);
        }
    }
}
