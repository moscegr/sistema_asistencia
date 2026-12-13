package com.cbtis134.sistema.service;

import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.BoletaSemestral.MateriaCalificacion;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * Genera la Boleta de Calificaciones oficial en PDF (orientación horizontal)
 * replicando el diseño institucional de SISEEMS e incluyendo QR de verificación.
 */
@Service
public class BoletaPdfService {

    private static final Color COLOR_BARRA_TITULO = new Color(112, 104, 104);
    private static final Color COLOR_FILA_ZEBRA = new Color(217, 217, 217);
    private static final Color COLOR_MODULO_PADRE = new Color(204, 204, 204);
    private static final Color COLOR_ALERTA_TEXTO = new Color(153, 27, 27);

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    public byte[] generarBoletaPdf(BoletaSemestral boleta) {
        if (boleta == null) {
            throw new IllegalArgumentException("La boleta no puede ser nula.");
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.LETTER.rotate(), 34, 34, 24, 24);
            PdfWriter.getInstance(document, baos);
            document.open();

            BaseFont bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BaseFont bfBold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);

            Font fTituloBarra = new Font(bfBold, 11, Font.NORMAL, Color.WHITE);
            Font fMetaLabel = new Font(bfBold, 8, Font.NORMAL, Color.BLACK);
            Font fMetaVal = new Font(bf, 8, Font.NORMAL, Color.BLACK);
            Font fTablaHeader = new Font(bfBold, 8, Font.NORMAL, Color.BLACK);
            Font fTablaData = new Font(bf, 8, Font.NORMAL, Color.BLACK);
            Font fTablaAlerta = new Font(bfBold, 8, Font.NORMAL, COLOR_ALERTA_TEXTO);
            Font fFirma = new Font(bf, 8.5f, Font.NORMAL, Color.BLACK);
            Font fPie = new Font(bf, 7, Font.ITALIC, new Color(90, 90, 90));

            // 1. Logo SEP superior izquierdo
            agregarLogoSep(document);

            // 2. Barra gris oscura "BOLETA DE CALIFICACIONES"
            PdfPTable barra = new PdfPTable(1);
            barra.setWidthPercentage(100);
            barra.setSpacingBefore(6);
            barra.setSpacingAfter(6);
            PdfPCell cBarra = new PdfPCell(new Phrase("BOLETA DE CALIFICACIONES", fTituloBarra));
            cBarra.setBackgroundColor(COLOR_BARRA_TITULO);
            cBarra.setHorizontalAlignment(Element.ALIGN_CENTER);
            cBarra.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cBarra.setBorder(Rectangle.NO_BORDER);
            cBarra.setPaddingTop(5);
            cBarra.setPaddingBottom(6);
            barra.addCell(cBarra);
            document.add(barra);

            // 3. Bloque de metadatos en 2 columnas
            PdfPTable meta = new PdfPTable(new float[]{60f, 40f});
            meta.setWidthPercentage(94);
            meta.setHorizontalAlignment(Element.ALIGN_CENTER);
            meta.setSpacingAfter(10);

            String subsistema = valorODefault(boleta.getSubsistema(),
                    "DIRECCIÓN GENERAL DE EDUCACIÓN TECNOLÓGICA INDUSTRIAL Y DE SERVICIOS");
            String plantel = valorODefault(boleta.getPlantel(), "CBTIS NO. 134");
            String cct = valorODefault(boleta.getClvCentro(), "12DCT0001L");

            PdfPCell metaIzq = new PdfPCell();
            metaIzq.setBorder(Rectangle.NO_BORDER);
            metaIzq.setPadding(2);
            metaIzq.addElement(lineaMeta("SUBSISTEMA: ", subsistema, fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("CARRERA: ", valorODefault(boleta.getCarrera(), "—"), fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("PLANTEL: ", plantel, fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("CLAVE DEL CENTRO DE TRABAJO: ", cct, fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("NO. CONTROL: ", valorODefault(boleta.getNoControl(), "—"), fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("NOMBRE: ", valorODefault(boleta.getNombreCompleto(), "—"), fMetaLabel, fMetaVal));
            metaIzq.addElement(lineaMeta("SEMESTRE: ", valorODefault(boleta.getSemestre(), "—"), fMetaLabel, fMetaVal));

            PdfPCell metaDer = new PdfPCell();
            metaDer.setBorder(Rectangle.NO_BORDER);
            metaDer.setPadding(2);
            metaDer.addElement(lineaMeta("TURNO: ", valorODefault(boleta.getTurno(), "—"), fMetaLabel, fMetaVal));
            metaDer.addElement(lineaMeta("GRUPO: ", valorODefault(boleta.getGrupo(), "—"), fMetaLabel, fMetaVal));
            metaDer.addElement(lineaMeta("GENERACION: ", valorODefault(boleta.getGeneracion(), "—"), fMetaLabel, fMetaVal));
            metaDer.addElement(lineaMeta("MODALIDAD: ", valorODefault(boleta.getModalidad(), "BT"), fMetaLabel, fMetaVal));
            metaDer.addElement(lineaMeta("PERIODO: ", valorODefault(boleta.getPeriodo(), "—"), fMetaLabel, fMetaVal));

            meta.addCell(metaIzq);
            meta.addCell(metaDer);
            document.add(meta);

            // 4. Tabla de materias
            boolean mostrarFinal = tieneColumnaFinal(boleta.getMaterias());
            float[] widths = mostrarFinal
                    ? new float[]{15f, 38f, 6.5f, 6.5f, 6.5f, 7f, 6.5f, 6.5f, 7.5f}
                    : new float[]{17f, 43f, 6.5f, 6.5f, 6.5f, 7f, 6.5f, 7f};

            PdfPTable tabla = new PdfPTable(widths);
            tabla.setWidthPercentage(96);
            tabla.setHorizontalAlignment(Element.ALIGN_CENTER);
            tabla.setHeaderRows(1);

            agregarHeaderCelda(tabla, "MATERIAS", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "ASIGNATURA/ MODULO", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "1ER. P.", fTablaHeader, Element.ALIGN_CENTER);
            agregarHeaderCelda(tabla, "2DO. P.", fTablaHeader, Element.ALIGN_CENTER);
            agregarHeaderCelda(tabla, "3ER. P.", fTablaHeader, Element.ALIGN_CENTER);
            agregarHeaderCelda(tabla, "1ER. A.", fTablaHeader, Element.ALIGN_CENTER);
            agregarHeaderCelda(tabla, "2DO. A.", fTablaHeader, Element.ALIGN_CENTER);
            agregarHeaderCelda(tabla, "3ER. A.", fTablaHeader, Element.ALIGN_CENTER);
            if (mostrarFinal) {
                agregarHeaderCelda(tabla, "FINAL", fTablaHeader, Element.ALIGN_CENTER);
            }

            List<MateriaCalificacion> materias = boleta.getMaterias();
            for (int i = 0; i < materias.size(); i++) {
                MateriaCalificacion m = materias.get(i);
                Color bg = m.isEsModuloPadre()
                        ? COLOR_MODULO_PADRE
                        : (i % 2 == 1 ? COLOR_FILA_ZEBRA : Color.WHITE);

                String colClave = !vacio(m.getClaveMateria())
                        ? m.getClaveMateria()
                        : (!vacio(m.getTipoAcreditacion()) ? m.getTipoAcreditacion() : "—");

                String colNombre = valorODefault(m.getNombreAsignatura(), "—");
                if (!vacio(m.getNombreDocente())) {
                    colNombre += "\nDocente: " + m.getNombreDocente();
                }

                agregarDataCelda(tabla, colClave, fTablaData, bg, Element.ALIGN_LEFT);
                agregarDataCelda(tabla, colNombre, fTablaData, bg, Element.ALIGN_LEFT);
                agregarCalifCelda(tabla, m.getParcial1(), fTablaData, fTablaAlerta, bg);
                agregarCalifCelda(tabla, m.getParcial2(), fTablaData, fTablaAlerta, bg);
                agregarCalifCelda(tabla, m.getParcial3(), fTablaData, fTablaAlerta, bg);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia1()), fTablaData, bg, Element.ALIGN_CENTER);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia2()), fTablaData, bg, Element.ALIGN_CENTER);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia3()), fTablaData, bg, Element.ALIGN_CENTER);
                if (mostrarFinal) {
                    agregarCalifCelda(tabla, m.getCalificacionFinal(), fTablaData, fTablaAlerta, bg);
                }
            }
            document.add(tabla);

            // 5. Firma del Director + QR de verificación en pie
            PdfPTable footer = new PdfPTable(new float[]{20f, 60f, 20f});
            footer.setWidthPercentage(96);
            footer.setSpacingBefore(22);

            PdfPCell cIzq = new PdfPCell();
            cIzq.setBorder(Rectangle.NO_BORDER);
            footer.addCell(cIzq);

            PdfPCell cCentro = new PdfPCell();
            cCentro.setBorder(Rectangle.NO_BORDER);
            cCentro.setHorizontalAlignment(Element.ALIGN_CENTER);
            cCentro.setVerticalAlignment(Element.ALIGN_MIDDLE);
            String nombreDirector = obtenerNombreDirector();
            Paragraph pDir = new Paragraph(nombreDirector, fFirma);
            pDir.setAlignment(Element.ALIGN_CENTER);
            pDir.setSpacingAfter(18);
            Paragraph pLinea = new Paragraph("________________________________________", fFirma);
            pLinea.setAlignment(Element.ALIGN_CENTER);
            pLinea.setSpacingAfter(2);
            Paragraph pCargo = new Paragraph("EL DIRECTOR DEL PLANTEL", fFirma);
            pCargo.setAlignment(Element.ALIGN_CENTER);
            cCentro.addElement(pDir);
            cCentro.addElement(pLinea);
            cCentro.addElement(pCargo);
            footer.addCell(cCentro);

            PdfPCell cQr = new PdfPCell();
            cQr.setBorder(Rectangle.NO_BORDER);
            cQr.setHorizontalAlignment(Element.ALIGN_RIGHT);
            cQr.setVerticalAlignment(Element.ALIGN_MIDDLE);
            Image qrImg = generarImagenQr(boleta);
            if (qrImg != null) {
                qrImg.scaleAbsolute(54, 54);
                qrImg.setAlignment(Element.ALIGN_RIGHT);
                cQr.addElement(qrImg);
            }
            footer.addCell(cQr);

            document.add(footer);

            Paragraph pLeyenda = new Paragraph(
                    "Documento informativo generado por el Portal Escolar " + plantel +
                            "  |  Corte SISEEMS: " + valorODefault(boleta.getFechaCorte(), "Vigente") +
                            (boleta.getPromedioGeneral() != null ? "  |  Promedio calculado: " + boleta.getPromedioGeneral() : ""),
                    fPie);
            pLeyenda.setAlignment(Element.ALIGN_CENTER);
            pLeyenda.setSpacingBefore(8);
            document.add(pLeyenda);

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Error generando la boleta PDF: " + e.getMessage(), e);
        }
    }

    private void agregarLogoSep(Document document) {
        String[] rutas = {"/static/img/logo_sep_transparente.png", "/static/img/logoSep.png", "/static/img/logo_sep_educacion.png"};
        for (String ruta : rutas) {
            try (InputStream is = getClass().getResourceAsStream(ruta)) {
                if (is != null) {
                    byte[] imgBytes = is.readAllBytes();
                    if (imgBytes.length > 0) {
                        Image logo = Image.getInstance(imgBytes);
                        logo.scaleToFit(140, 42);
                        logo.setAlignment(Element.ALIGN_LEFT);
                        document.add(logo);
                        return;
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private Image generarImagenQr(BoletaSemestral boleta) {
        try {
            String contenido = "CBTIS134|" + valorODefault(boleta.getNoControl(), "") + "|"
                    + valorODefault(boleta.getPeriodo(), "") + "|" + valorODefault(boleta.getFechaCorte(), "");
            BitMatrix matrix = new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, 140, 140);
            ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", pngOut);
            return Image.getInstance(pngOut.toByteArray());
        } catch (Exception e) {
            return null;
        }
    }

    private String obtenerNombreDirector() {
        if (mongoTemplate != null) {
            try {
                org.bson.Document doc = mongoTemplate.findById("sistema", org.bson.Document.class, "configuracion");
                if (doc != null) {
                    String dir = doc.getString("nombre_director");
                    if (dir != null && !dir.isBlank()) {
                        return dir.trim().toUpperCase();
                    }
                }
            } catch (Exception ignored) {}
        }
        return "JOSE MARTIN RODEA ZUÑIGA";
    }

    private Paragraph lineaMeta(String etiqueta, String valor, Font fLabel, Font fVal) {
        Paragraph p = new Paragraph();
        p.setLeading(11f);
        p.add(new Phrase(etiqueta, fLabel));
        p.add(new Phrase(valor, fVal));
        return p;
    }

    private void agregarHeaderCelda(PdfPTable tabla, String texto, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, font));
        cell.setBackgroundColor(Color.WHITE);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderWidth(0.8f);
        cell.setBorderColor(Color.BLACK);
        cell.setPadding(4.5f);
        tabla.addCell(cell);
    }

    private void agregarDataCelda(PdfPTable tabla, String texto, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderWidth(0.6f);
        cell.setBorderColor(Color.BLACK);
        cell.setPadding(4f);
        tabla.addCell(cell);
    }

    private void agregarCalifCelda(PdfPTable tabla, String texto, Font normal, Font alerta, Color bg) {
        String val = valorOEmpty(texto);
        boolean reprobada = esReprobatoria(val);
        agregarDataCelda(tabla, val, reprobada ? alerta : normal, bg, Element.ALIGN_CENTER);
    }

    private boolean esReprobatoria(String val) {
        if (val.isEmpty()) return false;
        if ("NA".equalsIgnoreCase(val) || "NP".equalsIgnoreCase(val)) return true;
        try {
            return Double.parseDouble(val.replace(",", ".")) < 6.0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean tieneColumnaFinal(List<MateriaCalificacion> materias) {
        if (materias == null) return false;
        return materias.stream().anyMatch(m -> !vacio(m.getCalificacionFinal()));
    }

    private boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    private String valorOEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private String valorODefault(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }
}
