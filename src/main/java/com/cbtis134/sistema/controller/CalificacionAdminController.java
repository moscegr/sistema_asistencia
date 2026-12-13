package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.ImportacionSabana;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.BoletaSemestralRepository;
import com.cbtis134.sistema.repository.ImportacionSabanaRepository;
import com.cbtis134.sistema.service.BoletaPdfService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService.ResultadoParseo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/calificaciones")
public class CalificacionAdminController {

    private static final long MAX_FILE_BYTES = 15L * 1024 * 1024;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private SabanaSiseemsParserService parserService;

    @Autowired
    private BoletaPdfService boletaPdfService;

    @Autowired
    private BoletaSemestralRepository boletaRepository;

    @Autowired
    private ImportacionSabanaRepository importacionRepository;

    @Autowired
    private AlumnoRepository alumnoRepository;

    @PostMapping("/importar-sabana")
    public ResponseEntity<?> importarSabana(
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(value = "periodo", required = false) String periodoOverride,
            Authentication auth) {
        if (archivo == null || archivo.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Debes seleccionar un archivo de sábana SISEEMS."));
        }
        if (archivo.getSize() > MAX_FILE_BYTES) {
            return ResponseEntity.badRequest().body(Map.of("error", "El archivo excede el límite máximo permitido de 15 MB."));
        }

        try {
            ResultadoParseo res = parserService.parsear(
                    archivo.getInputStream(),
                    archivo.getOriginalFilename(),
                    periodoOverride
            );

            // Índice rápido de alumnos en el sistema por ncontrol/matricula para evitar N+1 consultas
            Map<String, Alumno> alumnosPorControl = new HashMap<>();
            for (Alumno al : alumnoRepository.findAll()) {
                if (al.getNcontrol() != null && !al.getNcontrol().isBlank()) {
                    alumnosPorControl.putIfAbsent(al.getNcontrol().trim().toUpperCase(Locale.ROOT), al);
                }
                if (al.getMatricula() != null && !al.getMatricula().isBlank()) {
                    alumnosPorControl.putIfAbsent(al.getMatricula().trim().toUpperCase(Locale.ROOT), al);
                }
            }

            // Mapa de boletas existentes en el periodo principal para upsert eficiente
            Map<String, BoletaSemestral> existentesPorClave = new HashMap<>();
            Set<String> periodosVistos = res.getBoletas().stream()
                    .map(BoletaSemestral::getPeriodo)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            for (String per : periodosVistos) {
                for (BoletaSemestral ex : boletaRepository.findByPeriodo(per)) {
                    existentesPorClave.put(ex.getNoControl() + "::" + ex.getPeriodo(), ex);
                }
            }

            List<BoletaSemestral> porGuardar = new ArrayList<>(res.getBoletas().size());
            List<Alumno> alumnosActualizados = new ArrayList<>();
            int vinculados = 0;
            int sinRegistro = 0;

            for (BoletaSemestral nueva : res.getBoletas()) {
                BoletaSemestral existente = existentesPorClave.get(nueva.getNoControl() + "::" + nueva.getPeriodo());
                if (existente != null) {
                    nueva.setId(existente.getId());
                }
                porGuardar.add(nueva);

                Alumno al = alumnosPorControl.get(nueva.getNoControl());
                if (al != null) {
                    vinculados++;
                    if (nueva.getPromedioGeneral() != null) {
                        al.setPromedio(nueva.getPromedioGeneral());
                        alumnosActualizados.add(al);
                    }
                } else {
                    sinRegistro++;
                }
            }

            boletaRepository.saveAll(porGuardar);
            if (!alumnosActualizados.isEmpty()) {
                alumnoRepository.saveAll(alumnosActualizados);
            }

            ImportacionSabana aud = new ImportacionSabana();
            aud.setNombreArchivo(archivo.getOriginalFilename());
            aud.setPeriodo(res.getPeriodoDetectado());
            aud.setSubidoPor(auth != null ? auth.getName() : "ADMIN");
            aud.setFechaImportacion(LocalDateTime.now().format(TS_FMT));
            aud.setTotalFilas(res.getTotalFilas());
            aud.setTotalAlumnos(res.getBoletas().size());
            aud.setTotalMaterias(res.getTotalMaterias());
            aud.setAlumnosVinculadosEnSistema(vinculados);
            aud.setAlumnosSinRegistroEnSistema(sinRegistro);
            importacionRepository.save(aud);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", true);
            body.put("periodo", res.getPeriodoDetectado());
            body.put("totalFilas", res.getTotalFilas());
            body.put("totalAlumnos", res.getBoletas().size());
            body.put("totalMaterias", res.getTotalMaterias());
            body.put("alumnosVinculadosEnSistema", vinculados);
            body.put("alumnosSinRegistroEnSistema", sinRegistro);
            body.put("fechaCorte", aud.getFechaImportacion());
            return ResponseEntity.ok(body);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No se pudo procesar el archivo: " + ex.getMessage()));
        }
    }

    @GetMapping("/periodos")
    public List<String> listarPeriodos() {
        return boletaRepository.findAll().stream()
                .map(BoletaSemestral::getPeriodo)
                .filter(p -> p != null && !p.isBlank())
                .distinct()
                .sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());
    }

    @GetMapping("/historial-importaciones")
    public List<ImportacionSabana> historialImportaciones() {
        return importacionRepository.findTop20ByOrderByFechaImportacionDesc();
    }

    @GetMapping("/resumen")
    public ResponseEntity<Map<String, Object>> obtenerResumen(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String turno,
            @RequestParam(required = false) String semestre,
            @RequestParam(required = false) String grupo,
            @RequestParam(required = false) String carrera,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean soloEnRiesgo,
            @RequestParam(required = false, defaultValue = "200") int limit) {

        List<String> periodos = listarPeriodos();
        String periodoActivo = (periodo != null && !periodo.isBlank())
                ? periodo.trim()
                : (periodos.isEmpty() ? "" : periodos.get(0));

        List<BoletaSemestral> base = periodoActivo.isEmpty()
                ? Collections.emptyList()
                : boletaRepository.findByPeriodo(periodoActivo);

        Set<String> turnosDisponibles = new TreeSet<>();
        Set<String> semestresDisponibles = new TreeSet<>();
        Set<String> gruposDisponibles = new TreeSet<>();
        Set<String> carrerasDisponibles = new TreeSet<>();
        for (BoletaSemestral b : base) {
            if (noVacio(b.getTurno())) turnosDisponibles.add(b.getTurno());
            if (noVacio(b.getSemestre())) semestresDisponibles.add(b.getSemestre());
            if (noVacio(b.getGrupo())) gruposDisponibles.add(b.getGrupo());
            if (noVacio(b.getCarrera())) carrerasDisponibles.add(b.getCarrera());
        }

        String qLower = q != null ? q.trim().toLowerCase(Locale.ROOT) : "";
        List<BoletaSemestral> filtradas = base.stream().filter(b -> {
            if (noVacio(turno) && !turno.trim().equalsIgnoreCase(safe(b.getTurno()))) return false;
            if (noVacio(semestre) && !semestre.trim().equalsIgnoreCase(safe(b.getSemestre()))) return false;
            if (noVacio(grupo) && !grupo.trim().equalsIgnoreCase(safe(b.getGrupo()))) return false;
            if (noVacio(carrera) && !carrera.trim().equalsIgnoreCase(safe(b.getCarrera()))) return false;
            if (soloEnRiesgo && b.getMateriasReprobadas() <= 0) return false;
            if (!qLower.isEmpty()) {
                String haystack = (safe(b.getNoControl()) + " " + safe(b.getNombreCompleto()) + " " + safe(b.getCurp()) + " " + safe(b.getGrupo()))
                        .toLowerCase(Locale.ROOT);
                if (!haystack.contains(qLower)) return false;
            }
            return true;
        }).sorted(Comparator.comparing((BoletaSemestral b) -> safe(b.getGrupo()))
                .thenComparing(b -> safe(b.getNombreCompleto()))).collect(Collectors.toList());

        long enRiesgo = filtradas.stream().filter(b -> b.getMateriasReprobadas() > 0).count();
        OptionalDouble avg = filtradas.stream()
                .map(BoletaSemestral::getPromedioGeneral)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .average();

        int maxLimit = Math.max(1, Math.min(limit, 1000));
        List<Map<String, Object>> items = filtradas.stream()
                .limit(maxLimit)
                .map(this::resumenBoletaDto)
                .collect(Collectors.toList());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("periodoActivo", periodoActivo);
        resp.put("periodos", periodos);
        resp.put("totalAlumnos", filtradas.size());
        resp.put("alumnosEnRiesgo", enRiesgo);
        resp.put("promedioPlantel", avg.isPresent() ? Math.round(avg.getAsDouble() * 10.0) / 10.0 : null);
        resp.put("turnos", turnosDisponibles);
        resp.put("semestres", semestresDisponibles);
        resp.put("grupos", gruposDisponibles);
        resp.put("carreras", carrerasDisponibles);
        resp.put("boletas", items);
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/alumno/{noControl}")
    public ResponseEntity<List<BoletaSemestral>> obtenerPorAlumno(@PathVariable String noControl) {
        if (noControl == null || noControl.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        String nc = noControl.trim().toUpperCase(Locale.ROOT);
        return ResponseEntity.ok(boletaRepository.findByNoControlOrderByPeriodoDesc(nc));
    }

    @GetMapping("/alumno/{noControl}/boleta.pdf")
    public ResponseEntity<byte[]> descargarBoletaPdf(
            @PathVariable String noControl,
            @RequestParam(required = false) String periodo) {
        if (noControl == null || noControl.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        String nc = noControl.trim().toUpperCase(Locale.ROOT);
        Optional<BoletaSemestral> boletaOpt = (periodo != null && !periodo.isBlank())
                ? boletaRepository.findFirstByNoControlAndPeriodo(nc, periodo.trim())
                : boletaRepository.findByNoControlOrderByPeriodoDesc(nc).stream().findFirst();

        if (boletaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        byte[] pdf = boletaPdfService.generarBoletaPdf(boletaOpt.get());
        String cleanFile = "Boleta_" + nc.replaceAll("[^A-Z0-9_-]", "") + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + cleanFile + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, no-cache, must-revalidate")
                .body(pdf);
    }

    private Map<String, Object> resumenBoletaDto(BoletaSemestral b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("noControl", b.getNoControl());
        m.put("nombreCompleto", b.getNombreCompleto());
        m.put("carrera", b.getCarrera());
        m.put("turno", b.getTurno());
        m.put("semestre", b.getSemestre());
        m.put("grupo", b.getGrupo());
        m.put("periodo", b.getPeriodo());
        m.put("fechaCorte", b.getFechaCorte());
        m.put("promedioGeneral", b.getPromedioGeneral());
        m.put("materiasReprobadas", b.getMateriasReprobadas());
        m.put("totalMaterias", b.getTotalMaterias());
        return m;
    }

    private boolean noVacio(String s) {
        return s != null && !s.isBlank();
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
