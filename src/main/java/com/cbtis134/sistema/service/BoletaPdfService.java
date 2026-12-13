package com.cbtis134.sistema.service;

import com.cbtis134.sistema.config.ImageOptimizer;
import com.cbtis134.sistema.model.Alumno;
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
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Genera la Boleta de Calificaciones oficial en PDF (orientación horizontal)
 * replicando fielmente el diseño oficial de SISEEMS e integrando nombre/firma
 * del director desde la configuración institucional.
 */
@Service
public class BoletaPdfService {

    private static final Color COLOR_BARRA_TITULO = new Color(112, 104, 104);
    private static final Color COLOR_FILA_ZEBRA = new Color(204, 204, 204);
    private static final Color COLOR_MODULO_PADRE = new Color(204, 204, 204);
    private static final Color COLOR_ALERTA_TEXTO = new Color(153, 27, 27);

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    public byte[] generarBoletaPdf(BoletaSemestral boleta) {
        return generarBoletaPdf(boleta, null);
    }

    public byte[] generarBoletaPdf(BoletaSemestral boleta, Alumno alumnoRespaldo) {
        if (boleta == null) {
            throw new IllegalArgumentException("La boleta no puede ser nula.");
        }

        org.bson.Document cfgSistema = obtenerDocumentoConfigSistema();

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            // Hoja carta vertical; toda la boleta se compacta en la mitad superior (~138 mm / <= 396 pt)
            Document document = new Document(PageSize.LETTER, 24, 24, 18, 18);
            PdfWriter.getInstance(document, baos);
            document.open();

            BaseFont bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BaseFont bfBold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);

            Font fTituloBarra = new Font(bfBold, 9.5f, Font.NORMAL, Color.WHITE);
            Font fMetaLabel = new Font(bfBold, 7f, Font.NORMAL, Color.BLACK);
            Font fMetaVal = new Font(bf, 7f, Font.NORMAL, Color.BLACK);
            Font fTablaHeader = new Font(bfBold, 6.8f, Font.NORMAL, Color.BLACK);
            Font fTablaData = new Font(bf, 6.8f, Font.NORMAL, Color.BLACK);
            Font fTablaAlerta = new Font(bfBold, 6.8f, Font.NORMAL, COLOR_ALERTA_TEXTO);
            Font fFirma = new Font(bf, 7.5f, Font.NORMAL, Color.BLACK);
            Font fPie = new Font(bf, 6f, Font.ITALIC, new Color(90, 90, 90));

            // 1. Logo SEP superior izquierdo
            agregarLogoSep(document);

            // 2. Barra gris oscura "BOLETA DE CALIFICACIONES"
            PdfPTable barra = new PdfPTable(1);
            barra.setWidthPercentage(100);
            barra.setSpacingBefore(3);
            barra.setSpacingAfter(4);
            PdfPCell cBarra = new PdfPCell(new Phrase("BOLETA DE CALIFICACIONES", fTituloBarra));
            cBarra.setBackgroundColor(COLOR_BARRA_TITULO);
            cBarra.setHorizontalAlignment(Element.ALIGN_CENTER);
            cBarra.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cBarra.setBorder(Rectangle.NO_BORDER);
            cBarra.setPaddingTop(3.5f);
            cBarra.setPaddingBottom(4f);
            barra.addCell(cBarra);
            document.add(barra);

            // 3. Metadatos en estructura idéntica al formato oficial SISEEMS
            String subsistema = valorODefault(boleta.getSubsistema(),
                    "DIRECCIÓN GENERAL DE EDUCACIÓN TECNOLÓGICA INDUSTRIAL Y DE SERVICIOS");
            String plantelCfg = cfgSistema != null ? cfgSistema.getString("nombre_plantel") : null;
            String cctCfg = cfgSistema != null ? cfgSistema.getString("cct_escuela") : null;
            String plantel = valorODefault(boleta.getPlantel(), valorODefault(plantelCfg, "CBTIS NO. 134"));
            String cct = valorODefault(boleta.getClvCentro(), valorODefault(cctCfg, "12DCT0001L"));

            String carreraRes = valorODefault(boleta.getCarrera(),
                    alumnoRespaldo != null ? valorODefault(alumnoRespaldo.getEspecialidad(), "—") : "—");
            String turnoRes = valorODefault(boleta.getTurno(),
                    alumnoRespaldo != null ? valorODefault(alumnoRespaldo.getTurno(), "—") : "—");
            String semFuente = valorODefault(boleta.getSemestre(),
                    alumnoRespaldo != null ? valorOEmpty(alumnoRespaldo.getGrado()) : "");
            String grupoFuente = valorODefault(boleta.getGrupo(),
                    alumnoRespaldo != null ? valorOEmpty(alumnoRespaldo.getGrupo()) : "");
            String ncRes = valorODefault(boleta.getNoControl(),
                    alumnoRespaldo != null ? valorODefault(alumnoRespaldo.getNcontrol(), "—") : "—");
            String nombreRes = valorODefault(boleta.getNombreCompleto(), construirNombreAlumno(alumnoRespaldo));

            String semestreNum = normalizarSemestreNumero(semFuente);
            String grupoFmt = formatearGrupo(semestreNum, grupoFuente);
            String generacionFmt = resolverGeneracion(boleta.getGeneracion(), ncRes);

            PdfPTable meta = new PdfPTable(new float[]{60f, 40f});
            meta.setWidthPercentage(98);
            meta.setHorizontalAlignment(Element.ALIGN_CENTER);
            meta.setSpacingAfter(5);

            PdfPCell rowSub = celdaMeta(lineaMeta("SUBSISTEMA: ", subsistema, fMetaLabel, fMetaVal));
            rowSub.setColspan(2);
            meta.addCell(rowSub);

            PdfPCell rowCar = celdaMeta(lineaMeta("CARRERA: ", carreraRes, fMetaLabel, fMetaVal));
            rowCar.setColspan(2);
            meta.addCell(rowCar);

            meta.addCell(celdaMeta(lineaMeta("PLANTEL: ", plantel, fMetaLabel, fMetaVal)));
            meta.addCell(celdaMeta(lineaMeta("TURNO: ", turnoRes, fMetaLabel, fMetaVal)));

            meta.addCell(celdaMeta(lineaMeta("CLAVE DEL CENTRO DE TRABAJO: ", cct, fMetaLabel, fMetaVal)));
            meta.addCell(celdaMeta(lineaMeta("GRUPO: ", valorODefault(grupoFmt, "—"), fMetaLabel, fMetaVal)));

            meta.addCell(celdaMeta(lineaMeta("NO. CONTROL: ", ncRes, fMetaLabel, fMetaVal)));
            meta.addCell(celdaMeta(lineaMeta("GENERACION: ", valorODefault(generacionFmt, "—"), fMetaLabel, fMetaVal)));

            meta.addCell(celdaMeta(lineaMeta("NOMBRE: ", valorODefault(nombreRes, "—"), fMetaLabel, fMetaVal)));
            meta.addCell(celdaMeta(lineaMeta("MODALIDAD: ", valorODefault(boleta.getModalidad(), "BT"), fMetaLabel, fMetaVal)));

            meta.addCell(celdaMeta(lineaMeta("SEMESTRE: ", valorODefault(semestreNum, "—"), fMetaLabel, fMetaVal)));
            meta.addCell(celdaMeta(new Phrase("")));

            document.add(meta);

            // 4. Tabla de materias (estructura unificada de 9 columnas; si SISEEMS no exportó clave, muestra "NO.")
            List<MateriaCalificacion> materias = boleta.getMaterias();
            boolean tieneClaves = tieneClavesMateria(materias);
            float[] widths = tieneClaves
                    ? new float[]{17f, 38f, 6.4f, 6.4f, 6.4f, 6.4f, 6.4f, 6.4f, 6.6f}
                    : new float[]{5.5f, 49.5f, 6.4f, 6.4f, 6.4f, 6.4f, 6.4f, 6.4f, 6.6f};

            PdfPTable tabla = new PdfPTable(widths);
            tabla.setWidthPercentage(100);
            tabla.setHorizontalAlignment(Element.ALIGN_CENTER);
            tabla.setHeaderRows(1);

            if (tieneClaves) {
                agregarHeaderCelda(tabla, "MATERIAS", fTablaHeader, Element.ALIGN_LEFT);
            } else {
                agregarHeaderCelda(tabla, "NO.", fTablaHeader, Element.ALIGN_CENTER);
            }
            agregarHeaderCelda(tabla, "ASIGNATURA/ MODULO", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "1ER. P.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "2DO. P.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "3ER. P.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "1ER. A.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "2DO. A.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "3ER. A.", fTablaHeader, Element.ALIGN_LEFT);
            agregarHeaderCelda(tabla, "FINAL", fTablaHeader, Element.ALIGN_LEFT);

            int numeroMateria = 0;
            for (int i = 0; i < materias.size(); i++) {
                MateriaCalificacion m = materias.get(i);
                Color bg = m.isEsModuloPadre()
                        ? COLOR_MODULO_PADRE
                        : (i % 2 == 1 ? COLOR_FILA_ZEBRA : Color.WHITE);

                if (tieneClaves) {
                    agregarDataCelda(tabla, valorODefault(m.getClaveMateria(), "—"), fTablaData, bg, Element.ALIGN_LEFT);
                } else {
                    String colNo = m.isEsModuloPadre() ? "MOD" : String.valueOf(++numeroMateria);
                    agregarDataCelda(tabla, colNo, fTablaData, bg, Element.ALIGN_CENTER);
                }
                agregarDataCelda(tabla, valorOEmpty(m.getNombreAsignatura()), fTablaData, bg, Element.ALIGN_LEFT);
                agregarCalifCelda(tabla, m.getParcial1(), fTablaData, fTablaAlerta, bg);
                agregarCalifCelda(tabla, m.getParcial2(), fTablaData, fTablaAlerta, bg);
                agregarCalifCelda(tabla, m.getParcial3(), fTablaData, fTablaAlerta, bg);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia1()), fTablaData, bg, Element.ALIGN_LEFT);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia2()), fTablaData, bg, Element.ALIGN_LEFT);
                agregarDataCelda(tabla, valorOEmpty(m.getAsistencia3()), fTablaData, bg, Element.ALIGN_LEFT);
                agregarCalifCelda(tabla, m.getCalificacionFinal(), fTablaData, fTablaAlerta, bg);
            }
            document.add(tabla);

            // 5. Firma del Director (nombre + imagen de firma desde configuración) + QR de verificación
            PdfPTable footer = new PdfPTable(new float[]{20f, 60f, 20f});
            footer.setWidthPercentage(100);
            footer.setSpacingBefore(8);

            PdfPCell cIzq = new PdfPCell();
            cIzq.setBorder(Rectangle.NO_BORDER);
            footer.addCell(cIzq);

            PdfPCell cCentro = new PdfPCell();
            cCentro.setBorder(Rectangle.NO_BORDER);
            cCentro.setHorizontalAlignment(Element.ALIGN_CENTER);
            cCentro.setVerticalAlignment(Element.ALIGN_MIDDLE);

            String nombreDirector = obtenerNombreDirector(cfgSistema);
            Image firmaImg = cargarImagenFirmaDirector(cfgSistema);

            Paragraph pDir = new Paragraph(nombreDirector, fFirma);
            pDir.setAlignment(Element.ALIGN_CENTER);
            pDir.setSpacingAfter(firmaImg != null ? 2f : 12f);
            cCentro.addElement(pDir);

            if (firmaImg != null) {
                firmaImg.scaleToFit(105f, 28f);
                firmaImg.setAlignment(Element.ALIGN_CENTER);
                cCentro.addElement(firmaImg);
            }

            Paragraph pLinea = new Paragraph("____________________________________", fFirma);
            pLinea.setAlignment(Element.ALIGN_CENTER);
            pLinea.setSpacingAfter(1.5f);
            Paragraph pCargo = new Paragraph("EL DIRECTOR DEL PLANTEL", fFirma);
            pCargo.setAlignment(Element.ALIGN_CENTER);
            cCentro.addElement(pLinea);
            cCentro.addElement(pCargo);
            footer.addCell(cCentro);

            PdfPCell cQr = new PdfPCell();
            cQr.setBorder(Rectangle.NO_BORDER);
            cQr.setHorizontalAlignment(Element.ALIGN_RIGHT);
            cQr.setVerticalAlignment(Element.ALIGN_MIDDLE);
            Image qrImg = generarImagenQr(boleta);
            if (qrImg != null) {
                qrImg.scaleAbsolute(42, 42);
                qrImg.setAlignment(Element.ALIGN_RIGHT);
                cQr.addElement(qrImg);
            }
            footer.addCell(cQr);

            document.add(footer);

            Paragraph pLeyenda = new Paragraph(
                    "Documento informativo generado por el Portal Escolar " + plantel +
                            "  |  Periodo: " + valorODefault(boleta.getPeriodo(), "Vigente") +
                            "  |  Corte SISEEMS: " + valorODefault(boleta.getFechaCorte(), "Vigente") +
                            (boleta.getPromedioGeneral() != null ? "  |  Promedio calculado: " + boleta.getPromedioGeneral() : ""),
                    fPie);
            pLeyenda.setAlignment(Element.ALIGN_CENTER);
            pLeyenda.setSpacingBefore(4);
            document.add(pLeyenda);

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Error generando la boleta PDF: " + e.getMessage(), e);
        }
    }

    protected org.bson.Document obtenerDocumentoConfigSistema() {
        if (mongoTemplate == null) return null;
        try {
            return mongoTemplate.findById("sistema", org.bson.Document.class, "configuracion");
        } catch (Exception ignored) {
            return null;
        }
    }

    private String obtenerNombreDirector(org.bson.Document cfg) {
        if (cfg != null) {
            String dir = cfg.getString("nombre_director");
            if (dir != null && !dir.isBlank()) {
                return dir.trim().toUpperCase(Locale.ROOT);
            }
        }
        return "JOSE MARTIN RODEA ZUÑIGA";
    }

    private Image cargarImagenFirmaDirector(org.bson.Document cfg) {
        if (cfg == null) return null;
        try {
            String firmaB64 = cfg.getString("firma_director_base64");
            if (firmaB64 != null && ImageOptimizer.esBase64Imagen(firmaB64)) {
                byte[] bytes = ImageOptimizer.decodificarBase64Seguro(firmaB64);
                if (bytes != null && bytes.length > 0) {
                    return Image.getInstance(bytes);
                }
            }
            String firmaUrl = cfg.getString("firma_director_url");
            if (firmaUrl != null && !firmaUrl.isBlank()) {
                if (ImageOptimizer.esBase64Imagen(firmaUrl)) {
                    byte[] bytes = ImageOptimizer.decodificarBase64Seguro(firmaUrl);
                    if (bytes != null && bytes.length > 0) {
                        return Image.getInstance(bytes);
                    }
                }
                String filename = firmaUrl.contains("/") ? firmaUrl.substring(firmaUrl.lastIndexOf('/') + 1) : firmaUrl;
                int qIdx = filename.indexOf('?');
                if (qIdx >= 0) filename = filename.substring(0, qIdx);
                if (!filename.isBlank() && !filename.contains("..") && !filename.contains("\\")) {
                    List<File> dirs = List.of(
                            new File(ImageOptimizer.getUploadDir(), "logos"),
                            new File("/app/uploads/logos"),
                            new File(System.getProperty("user.dir"), "uploads/logos")
                    );
                    for (File dir : dirs) {
                        if (!dir.exists()) continue;
                        File canonicalDir = dir.getCanonicalFile();
                        File target = new File(canonicalDir, filename).getCanonicalFile();
                        if (target.getPath().startsWith(canonicalDir.getPath() + File.separator)
                                && target.exists() && target.isFile() && target.length() > 0) {
                            try (FileInputStream fis = new FileInputStream(target)) {
                                return Image.getInstance(fis.readAllBytes());
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static String normalizarSemestreNumero(String semRaw) {
        if (semRaw == null || semRaw.isBlank()) return "";
        String norm = Normalizer.normalize(semRaw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replace("°", "")
                .trim();
        if (norm.matches("^\\d+$")) return norm;
        if (norm.contains("PRIMER")) return "1";
        if (norm.contains("SEGUNDO")) return "2";
        if (norm.contains("TERCER")) return "3";
        if (norm.contains("CUARTO")) return "4";
        if (norm.contains("QUINTO")) return "5";
        if (norm.contains("SEXTO")) return "6";
        if (norm.contains("SEPTIMO")) return "7";
        if (norm.contains("OCTAVO")) return "8";
        String soloDig = norm.replaceAll("[^0-9]", "");
        return !soloDig.isEmpty() ? soloDig : semRaw.trim();
    }

    public static String formatearGrupo(String semestreNum, String grupoRaw) {
        String g = grupoRaw != null ? grupoRaw.trim().toUpperCase(Locale.ROOT) : "";
        if (g.isEmpty()) return "";
        if (g.matches("^\\d+.*")) return g;
        if (semestreNum != null && !semestreNum.isBlank()) {
            return semestreNum.trim() + g;
        }
        return g;
    }

    public static String resolverGeneracion(String genRaw, String noControl) {
        if (genRaw != null && !genRaw.isBlank()) {
            return genRaw.trim();
        }
        if (noControl != null && noControl.trim().matches("^\\d{2}.*")) {
            try {
                int yy = Integer.parseInt(noControl.trim().substring(0, 2));
                if (yy >= 18 && yy <= 40) {
                    int ini = 2000 + yy;
                    return ini + "-" + (ini + 3);
                }
            } catch (NumberFormatException ignored) {}
        }
        return "";
    }

    private void agregarLogoSep(Document document) {
        String[] rutas = {"/static/img/logo_sep_transparente.png", "/static/img/logoSep.png", "/static/img/logo_sep_educacion.png"};
        for (String ruta : rutas) {
            try (InputStream is = getClass().getResourceAsStream(ruta)) {
                if (is != null) {
                    byte[] imgBytes = is.readAllBytes();
                    if (imgBytes.length > 0) {
                        Image logo = Image.getInstance(imgBytes);
                        logo.scaleToFit(105, 28);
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

    private PdfPCell celdaMeta(Phrase phrase) {
        PdfPCell c = new PdfPCell(phrase);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingTop(0.7f);
        c.setPaddingBottom(0.7f);
        c.setPaddingLeft(2f);
        c.setPaddingRight(2f);
        return c;
    }

    private Paragraph lineaMeta(String etiqueta, String valor, Font fLabel, Font fVal) {
        Paragraph p = new Paragraph();
        p.setLeading(8.8f);
        p.add(new Phrase(etiqueta, fLabel));
        p.add(new Phrase(valor, fVal));
        return p;
    }

    private void agregarHeaderCelda(PdfPTable tabla, String texto, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, font));
        cell.setBackgroundColor(Color.WHITE);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderWidth(0.7f);
        cell.setBorderColor(Color.BLACK);
        cell.setPadding(3f);
        tabla.addCell(cell);
    }

    private void agregarDataCelda(PdfPTable tabla, String texto, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderWidth(0.5f);
        cell.setBorderColor(Color.BLACK);
        cell.setPadding(2.6f);
        tabla.addCell(cell);
    }

    private void agregarCalifCelda(PdfPTable tabla, String texto, Font normal, Font alerta, Color bg) {
        String val = valorOEmpty(texto);
        boolean reprobada = esReprobatoria(val);
        agregarDataCelda(tabla, val, reprobada ? alerta : normal, bg, Element.ALIGN_LEFT);
    }

    private boolean esReprobatoria(String val) {
        if (val.isEmpty()) return false;
        if ("NA".equalsIgnoreCase(val) || "NP".equalsIgnoreCase(val) || "NAC".equalsIgnoreCase(val)) return true;
        try {
            return Double.parseDouble(val.replace(",", ".")) < 6.0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean tieneClavesMateria(List<MateriaCalificacion> materias) {
        if (materias == null) return false;
        return materias.stream().anyMatch(m -> !vacio(m.getClaveMateria()));
    }

    private String construirNombreAlumno(Alumno al) {
        if (al == null) return "";
        String nom = valorOEmpty(al.getNombre());
        String pat = valorODefault(al.getPrimerApellido(), valorOEmpty(al.getApepat()));
        String mat = valorODefault(al.getSegundoApellido(), valorOEmpty(al.getApemat()));
        String apellidos = (pat + " " + mat).trim();
        return (apellidos.isEmpty() ? nom : (apellidos + " " + nom)).replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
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
