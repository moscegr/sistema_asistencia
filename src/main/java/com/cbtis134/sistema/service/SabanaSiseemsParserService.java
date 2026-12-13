package com.cbtis134.sistema.service;

import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.BoletaSemestral.MateriaCalificacion;
import org.apache.poi.ss.usermodel.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Servicio para parsear la sábana de calificaciones exportada desde SISEEMS
 * (detalle_calificaciones.xls en formato HTML-table, Excel binario .xls/.xlsx o .csv).
 */
@Service
public class SabanaSiseemsParserService {

    private static final DateTimeFormatter FECHA_CORTE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static class ResultadoParseo {
        private final List<BoletaSemestral> boletas;
        private final int totalFilas;
        private final int totalMaterias;
        private final int filasInvalidas;
        private final String periodoDetectado;
        private final List<String> advertencias;

        public ResultadoParseo(List<BoletaSemestral> boletas, int totalFilas, int totalMaterias,
                               int filasInvalidas, String periodoDetectado, List<String> advertencias) {
            this.boletas = boletas;
            this.totalFilas = totalFilas;
            this.totalMaterias = totalMaterias;
            this.filasInvalidas = filasInvalidas;
            this.periodoDetectado = periodoDetectado;
            this.advertencias = advertencias != null ? advertencias : Collections.emptyList();
        }

        public List<BoletaSemestral> getBoletas() { return boletas; }
        public int getTotalFilas() { return totalFilas; }
        public int getTotalMaterias() { return totalMaterias; }
        public int getFilasInvalidas() { return filasInvalidas; }
        public String getPeriodoDetectado() { return periodoDetectado; }
        public List<String> getAdvertencias() { return advertencias; }
    }

    public ResultadoParseo parsear(InputStream inputStream, String filename, String periodoOverride) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("El archivo está vacío.");
        }
        byte[] bytes = inputStream.readAllBytes();
        if (bytes.length == 0) {
            throw new IllegalArgumentException("El archivo enviado no contiene datos.");
        }

        List<List<String>> tabla;
        if (esHtmlTable(bytes)) {
            tabla = parsearHtmlTable(bytes);
        } else if (esArchivoCsv(bytes, filename)) {
            tabla = parsearCsv(bytes);
        } else {
            tabla = parsearExcelPoi(bytes);
        }

        if (tabla.isEmpty()) {
            throw new IllegalArgumentException("No se encontraron filas válidas en el archivo.");
        }

        int headerIdx = encontrarFilaCabecera(tabla);
        if (headerIdx < 0) {
            throw new IllegalArgumentException("No se detectaron las columnas esperadas de SISEEMS (NO CONTROL / NOMBRE ASIGNATURA).");
        }

        Map<String, Integer> colMap = mapearCabeceras(tabla.get(headerIdx));
        if (!colMap.containsKey("noControl") || !colMap.containsKey("asignatura")) {
            throw new IllegalArgumentException("El archivo debe contener al menos las columnas 'NO CONTROL' y 'NOMBRE ASIGNATURA'.");
        }

        String fechaCorte = LocalDateTime.now().format(FECHA_CORTE_FMT);
        String periodoOverrideClean = limpiarTexto(periodoOverride);
        Map<String, BoletaSemestral> boletasMap = new LinkedHashMap<>();
        int totalFilas = 0;
        int totalMaterias = 0;
        int filasInvalidas = 0;
        List<String> advertencias = new ArrayList<>();
        String primerPeriodoDetectado = "";

        for (int i = headerIdx + 1; i < tabla.size(); i++) {
            List<String> fila = tabla.get(i);
            if (fila == null || fila.isEmpty() || fila.stream().allMatch(String::isBlank)) continue;

            String rawNoControl = obtenerCelda(fila, colMap, "noControl");
            String noControl = rawNoControl.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
            String asignatura = obtenerCelda(fila, colMap, "asignatura");
            // Evitar filas repetidas de encabezado
            if ("NOCONTROL".equals(normalizarCabecera(rawNoControl))) continue;
            if (noControl.isEmpty() || asignatura.isEmpty()) {
                filasInvalidas++;
                if (advertencias.size() < 15) {
                    advertencias.add("Fila " + (i + 1) + " omitida por falta de No. Control o Asignatura.");
                }
                continue;
            }

            totalFilas++;

            String periodoFila = obtenerCelda(fila, colMap, "periodo");
            String periodoFinal = !periodoOverrideClean.isEmpty()
                    ? periodoOverrideClean
                    : (!periodoFila.isEmpty() ? periodoFila : "SEMESTRE ACTUAL");
            if (primerPeriodoDetectado.isEmpty()) {
                primerPeriodoDetectado = periodoFinal;
            }

            String curpNorm = obtenerCelda(fila, colMap, "curp").replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
            String key = noControl + "::" + periodoFinal;
            BoletaSemestral boleta = boletasMap.get(key);
            if (boleta == null) {
                boleta = new BoletaSemestral();
                boleta.setNoControl(noControl);
                boleta.setNoControlSiseems(noControl);
                boleta.setCurp(curpNorm);
                boleta.setClvCentro(obtenerCelda(fila, colMap, "clvCentro").toUpperCase());
                boleta.setPlantel(obtenerCelda(fila, colMap, "plantel"));
                boleta.setSubsistema("DIRECCIÓN GENERAL DE EDUCACIÓN TECNOLÓGICA INDUSTRIAL Y DE SERVICIOS");
                boleta.setCarrera(obtenerCelda(fila, colMap, "carrera"));
                boleta.setModalidad("BT");
                boleta.setGeneracion(obtenerCelda(fila, colMap, "generacion"));
                boleta.setTurno(obtenerCelda(fila, colMap, "turno"));
                boleta.setSemestre(obtenerCelda(fila, colMap, "semestre"));
                boleta.setGrupo(obtenerCelda(fila, colMap, "grupo").toUpperCase());
                boleta.setPeriodo(periodoFinal);
                boleta.setFechaCorte(fechaCorte);
                boleta.setNombreCompleto(armarNombreCompleto(fila, colMap));
                boletasMap.put(key, boleta);
            } else {
                // Completar campos de encabezado si faltaron en la primera fila
                if (boleta.getCurp().isEmpty()) boleta.setCurp(curpNorm);
                if (boleta.getGrupo().isEmpty()) boleta.setGrupo(obtenerCelda(fila, colMap, "grupo").toUpperCase());
            }

            MateriaCalificacion mat = new MateriaCalificacion();
            mat.setClaveMateria(obtenerCelda(fila, colMap, "claveMateria"));
            mat.setNombreAsignatura(asignatura);
            mat.setNombreDocente(obtenerCelda(fila, colMap, "docente"));
            mat.setRfcDocente(obtenerCelda(fila, colMap, "rfcDocente").toUpperCase());
            mat.setParcial1(limpiarCalificacion(obtenerCelda(fila, colMap, "p1")));
            mat.setParcial2(limpiarCalificacion(obtenerCelda(fila, colMap, "p2")));
            mat.setParcial3(limpiarCalificacion(obtenerCelda(fila, colMap, "p3")));
            mat.setCalificacionFinal(limpiarCalificacion(obtenerCelda(fila, colMap, "califFinal")));
            mat.setAsistencia1(limpiarCalificacion(obtenerCelda(fila, colMap, "a1")));
            mat.setAsistencia2(limpiarCalificacion(obtenerCelda(fila, colMap, "a2")));
            mat.setAsistencia3(limpiarCalificacion(obtenerCelda(fila, colMap, "a3")));
            mat.setTipoAcreditacion(obtenerCelda(fila, colMap, "tipoAcred").toUpperCase());
            mat.setFirmado(parsearFirmado(obtenerCelda(fila, colMap, "firmado")));
            mat.setEsModuloPadre(esModuloPadre(mat));

            boleta.getMaterias().add(mat);
            totalMaterias++;
        }

        List<BoletaSemestral> boletas = new ArrayList<>(boletasMap.values());
        for (BoletaSemestral b : boletas) {
            recalcularResumenBoleta(b);
        }

        if (boletas.isEmpty()) {
            throw new IllegalArgumentException("No se pudieron construir boletas válidas a partir del archivo.");
        }

        return new ResultadoParseo(boletas, totalFilas, totalMaterias, filasInvalidas,
                primerPeriodoDetectado.isEmpty() ? periodoOverrideClean : primerPeriodoDetectado,
                advertencias);
    }

    private boolean esHtmlTable(byte[] bytes) {
        int len = Math.min(bytes.length, 4096);
        String head = new String(bytes, 0, len, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        return head.contains("<table") || head.contains("<tr") || head.contains("<html") || head.contains("<!doctype");
    }

    private boolean esArchivoCsv(byte[] bytes, String filename) {
        if (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            return true;
        }
        // ZIP (XLSX) empieza con PK (0x50 0x4B); OLE2 (XLS binario) empieza con D0 CF 11 E0
        boolean esZip = bytes.length >= 2 && bytes[0] == 0x50 && bytes[1] == 0x4B;
        boolean esOle2 = bytes.length >= 4
                && (bytes[0] & 0xFF) == 0xD0
                && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11
                && (bytes[3] & 0xFF) == 0xE0;
        return !esZip && !esOle2;
    }

    private List<List<String>> parsearHtmlTable(byte[] bytes) {
        String html = decodificarTexto(bytes);
        Document doc = Jsoup.parse(html);
        Element tablaTarget = doc.selectFirst("table");
        List<List<String>> filas = new ArrayList<>();
        Elements trs = tablaTarget != null ? tablaTarget.select("tr") : doc.select("tr");
        for (Element tr : trs) {
            Elements celdas = tr.select("th, td");
            if (celdas.isEmpty()) continue;
            List<String> row = new ArrayList<>(celdas.size());
            for (Element td : celdas) {
                row.add(limpiarTexto(td.text()));
            }
            filas.add(row);
        }
        return filas;
    }

    private String decodificarTexto(byte[] bytes) {
        // Quitar UTF-8 BOM si existe
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        String sample = new String(bytes, 0, Math.min(bytes.length, 2048), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        if (sample.contains("charset=iso-8859-1") || sample.contains("charset=windows-1252")) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
        String utf8 = new String(bytes, StandardCharsets.UTF_8);
        if (utf8.indexOf('\uFFFD') >= 0) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
        return utf8;
    }

    private List<List<String>> parsearCsv(byte[] bytes) throws IOException {
        String texto = decodificarTexto(bytes);
        List<List<String>> filas = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new StringReader(texto))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                filas.add(parsearLineaCsv(line));
            }
        }
        return filas;
    }

    private List<String> parsearLineaCsv(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                cols.add(limpiarTexto(sb.toString()));
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        cols.add(limpiarTexto(sb.toString()));
        return cols;
    }

    private List<List<String>> parsearExcelPoi(byte[] bytes) throws IOException {
        List<List<String>> filas = new ArrayList<>();
        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            if (wb.getNumberOfSheets() == 0) return filas;
            Sheet sheet = wb.getSheetAt(0);
            FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
            for (Row row : sheet) {
                if (row == null) continue;
                int lastCell = row.getLastCellNum();
                if (lastCell <= 0) continue;
                List<String> vals = new ArrayList<>(lastCell);
                boolean tieneAlgo = false;
                for (int c = 0; c < lastCell; c++) {
                    Cell cell = row.getCell(c);
                    String val = cell == null ? "" : limpiarTexto(formatter.formatCellValue(cell, evaluator));
                    if (!val.isEmpty()) tieneAlgo = true;
                    vals.add(val);
                }
                if (tieneAlgo) filas.add(vals);
            }
        }
        return filas;
    }

    private int encontrarFilaCabecera(List<List<String>> tabla) {
        int maxScan = Math.min(tabla.size(), 15);
        for (int i = 0; i < maxScan; i++) {
            Map<String, Integer> map = mapearCabeceras(tabla.get(i));
            if (map.containsKey("noControl") && map.containsKey("asignatura")) {
                return i;
            }
        }
        return -1;
    }

    private Map<String, Integer> mapearCabeceras(List<String> headers) {
        Map<String, Integer> map = new HashMap<>();
        for (int idx = 0; idx < headers.size(); idx++) {
            String norm = normalizarCabecera(headers.get(idx));
            switch (norm) {
                case "CLVCENTRO", "CLAVECENTRO", "CCT" -> map.putIfAbsent("clvCentro", idx);
                case "PLANTEL" -> map.putIfAbsent("plantel", idx);
                case "CARRERA", "ESPECIALIDAD" -> map.putIfAbsent("carrera", idx);
                case "GENERACION" -> map.putIfAbsent("generacion", idx);
                case "TURNO" -> map.putIfAbsent("turno", idx);
                case "SEMESTRE", "GRADO" -> map.putIfAbsent("semestre", idx);
                case "GRUPO" -> map.putIfAbsent("grupo", idx);
                case "NOCONTROL", "NUMEROCONTROL", "MATRICULA" -> map.putIfAbsent("noControl", idx);
                case "NOMBRE", "NOMBREDELALUMNO", "ALUMNO" -> map.putIfAbsent("nombre", idx);
                case "PATERNO", "APELLIDOPATERNO", "PRIMERAPELLIDO" -> map.putIfAbsent("paterno", idx);
                case "MATERNO", "APELLIDOMATERNO", "SEGUNDOAPELLIDO" -> map.putIfAbsent("materno", idx);
                case "CURP" -> map.putIfAbsent("curp", idx);
                case "CLAVE", "CLAVEMATERIA", "CLAVEASIGNATURA", "CVEMATERIA", "CVEASIGNATURA", "CODIGOMATERIA", "IDMATERIA", "MATERIAS" -> map.putIfAbsent("claveMateria", idx);
                case "NOMBREASIGNATURA", "ASIGNATURA", "MATERIA", "ASIGNATURAMODULO" -> map.putIfAbsent("asignatura", idx);
                case "NOMBREDOCENTE", "DOCENTE" -> map.putIfAbsent("docente", idx);
                case "RFCDOCENTE", "RFC" -> map.putIfAbsent("rfcDocente", idx);
                case "PERIODO1", "PARCIAL1", "1ERP" -> map.putIfAbsent("p1", idx);
                case "PERIODO2", "PARCIAL2", "2DOP" -> map.putIfAbsent("p2", idx);
                case "PERIODO3", "PARCIAL3", "3ERP" -> map.putIfAbsent("p3", idx);
                case "CALIFICACION", "PROMEDIO", "PROMEDIOSISEEMS", "FINAL" -> map.putIfAbsent("califFinal", idx);
                case "ASISTENCIAPERIODO1", "ASISTP1", "1ERA" -> map.putIfAbsent("a1", idx);
                case "ASISTENCIAPERIODO2", "ASISTP2", "2DOA" -> map.putIfAbsent("a2", idx);
                case "ASISTENCIAPERIODO3", "ASISTP3", "3ERA" -> map.putIfAbsent("a3", idx);
                case "TIPOACRED", "TIPOACREDITACION", "TA" -> map.putIfAbsent("tipoAcred", idx);
                case "PERIODO", "CICLO", "CICLOESCOLAR" -> map.putIfAbsent("periodo", idx);
                case "FIRMADO" -> map.putIfAbsent("firmado", idx);
                default -> {}
            }
        }
        return map;
    }

    private String normalizarCabecera(String s) {
        if (s == null) return "";
        String sinAcentos = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private String obtenerCelda(List<String> fila, Map<String, Integer> colMap, String campo) {
        Integer idx = colMap.get(campo);
        if (idx == null || idx < 0 || idx >= fila.size()) return "";
        return limpiarTexto(fila.get(idx));
    }

    private String armarNombreCompleto(List<String> fila, Map<String, Integer> colMap) {
        String nombre = obtenerCelda(fila, colMap, "nombre");
        String paterno = obtenerCelda(fila, colMap, "paterno");
        String materno = obtenerCelda(fila, colMap, "materno");
        if (!paterno.isEmpty() || !materno.isEmpty()) {
            return limpiarTexto((paterno + " " + materno + " " + nombre).trim()).toUpperCase(Locale.ROOT);
        }
        return nombre.toUpperCase(Locale.ROOT);
    }

    private String limpiarTexto(String raw) {
        if (raw == null) return "";
        return raw.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
    }

    private String limpiarCalificacion(String raw) {
        String s = limpiarTexto(raw);
        if ("-".equals(s) || "NULL".equalsIgnoreCase(s)) return "";
        return s.toUpperCase(Locale.ROOT);
    }

    private Boolean parsearFirmado(String raw) {
        String s = limpiarTexto(raw).toUpperCase(Locale.ROOT);
        return "SI".equals(s) || "SÍ".equals(s) || "1".equals(s) || "TRUE".equals(s) || "FIRMADO".equals(s);
    }

    private boolean esModuloPadre(MateriaCalificacion m) {
        if (m.getNombreAsignatura() == null) return false;
        String norm = Normalizer.normalize(m.getNombreAsignatura(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
        boolean empiezaModulo = norm.startsWith("MODULO ") || norm.startsWith("MÓDULO ");
        boolean sinCalifs = m.getParcial1().isEmpty() && m.getParcial2().isEmpty() && m.getParcial3().isEmpty() && m.getCalificacionFinal().isEmpty();
        return empiezaModulo && sinCalifs;
    }

    public static void recalcularResumenBoleta(BoletaSemestral b) {
        double suma = 0.0;
        int conteoNumericas = 0;
        int reprobadas = 0;
        int totalActivas = 0;

        for (MateriaCalificacion m : b.getMaterias()) {
            if (m.isEsModuloPadre()) continue;
            totalActivas++;

            Double calFinalNum = parseDoubleNullable(m.getCalificacionFinal());
            Double calMateria = calFinalNum;
            if (calMateria == null) {
                double sPar = 0.0;
                int cPar = 0;
                for (String p : List.of(safe(m.getParcial1()), safe(m.getParcial2()), safe(m.getParcial3()))) {
                    Double pn = parseDoubleNullable(p);
                    if (pn != null) {
                        sPar += pn;
                        cPar++;
                    }
                }
                if (cPar > 0) {
                    calMateria = sPar / cPar;
                }
            }

            if (calMateria != null) {
                suma += calMateria;
                conteoNumericas++;
            }

            boolean tieneReprobado = false;
            for (String p : List.of(safe(m.getParcial1()), safe(m.getParcial2()), safe(m.getParcial3()))) {
                Double pn = parseDoubleNullable(p);
                if (pn != null && pn < 6.0) {
                    tieneReprobado = true;
                    break;
                }
            }
            if (calFinalNum != null && calFinalNum < 6.0) {
                tieneReprobado = true;
            }
            String ta = safe(m.getTipoAcreditacion()).toUpperCase(Locale.ROOT);
            if ("NA".equals(ta) || "NP".equals(ta)) {
                tieneReprobado = true;
            }
            if (tieneReprobado) {
                reprobadas++;
            }
        }

        b.setTotalMaterias(totalActivas);
        b.setMateriasReprobadas(reprobadas);
        if (conteoNumericas > 0) {
            b.setPromedioGeneral(Math.round((suma / conteoNumericas) * 10.0) / 10.0);
        } else {
            b.setPromedioGeneral(null);
        }
    }

    private static Double parseDoubleNullable(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return Double.parseDouble(val.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
