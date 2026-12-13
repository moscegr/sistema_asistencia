package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.BoletaSemestral.MateriaCalificacion;
import com.cbtis134.sistema.model.ImportacionSabana;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.BoletaSemestralRepository;
import com.cbtis134.sistema.repository.ImportacionSabanaRepository;
import com.cbtis134.sistema.service.BoletaPdfService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService.ResultadoParseo;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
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
    private static final DateTimeFormatter CORTE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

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

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    public CalificacionAdminController() {}

    public CalificacionAdminController(
            SabanaSiseemsParserService parserService,
            BoletaPdfService boletaPdfService,
            BoletaSemestralRepository boletaRepository,
            ImportacionSabanaRepository importacionRepository,
            AlumnoRepository alumnoRepository,
            MongoTemplate mongoTemplate) {
        this.parserService = parserService;
        this.boletaPdfService = boletaPdfService;
        this.boletaRepository = boletaRepository;
        this.importacionRepository = importacionRepository;
        this.alumnoRepository = alumnoRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public static class AlumnoIndexEntry {
        public final String id;
        public final String ncontrol;
        public final String matricula;
        public final String curp;
        public final String nombreCompleto;
        public final String grado;
        public final String grupo;
        public final String especialidad;
        public final String turno;

        public AlumnoIndexEntry(String id, String ncontrol, String matricula, String curp,
                                String nombreCompleto, String grado, String grupo,
                                String especialidad, String turno) {
            this.id = id;
            this.ncontrol = ncontrol;
            this.matricula = matricula;
            this.curp = curp;
            this.nombreCompleto = nombreCompleto;
            this.grado = grado;
            this.grupo = grupo;
            this.especialidad = especialidad;
            this.turno = turno;
        }
    }

    public static class IndiceAlumnos {
        public final Map<String, AlumnoIndexEntry> porNcontrol = new HashMap<>();
        public final Map<String, AlumnoIndexEntry> porCurp = new HashMap<>();
        public final List<AlumnoIndexEntry> todos = new ArrayList<>();
    }

    @PostMapping("/prevalidar-sabana")
    public ResponseEntity<?> prevalidarSabana(
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(value = "periodo", required = false) String periodoOverride) {
        if (archivo == null || archivo.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Debes seleccionar un archivo para validar."));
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

            IndiceAlumnos indice = construirIndiceAlumnos();
            Map<String, BoletaSemestral> existentes = new HashMap<>();
            Set<String> periodosVistos = res.getBoletas().stream()
                    .map(BoletaSemestral::getPeriodo)
                    .filter(this::noVacio)
                    .collect(Collectors.toSet());
            for (String per : periodosVistos) {
                for (BoletaSemestral ex : boletaRepository.findByPeriodo(per)) {
                    existentes.put(normalizarClave(ex.getNoControl()) + "::" + ex.getPeriodo(), ex);
                }
            }

            int coincidenNcontrol = 0;
            int coincidenCurp = 0;
            int sinRegistro = 0;
            int boletasExistentes = 0;

            Set<String> alumnosConBoletaIds = new HashSet<>();
            List<Map<String, Object>> muestraPorCurp = new ArrayList<>();
            List<Map<String, Object>> muestraSinRegistro = new ArrayList<>();

            for (BoletaSemestral b : res.getBoletas()) {
                String ncOrig = b.getNoControl();
                AlumnoIndexEntry match = emparejarBoletaConIndice(b, indice, true);
                if (match != null) {
                    if (match.id != null) alumnosConBoletaIds.add(match.id);
                    if ("NCONTROL".equals(b.getTipoCoincidencia())) {
                        coincidenNcontrol++;
                    } else if ("CURP".equals(b.getTipoCoincidencia())) {
                        coincidenCurp++;
                        if (muestraPorCurp.size() < 20) {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("noControlSiseems", ncOrig);
                            m.put("noControlSistema", match.ncontrol);
                            m.put("curp", b.getCurp());
                            m.put("nombre", b.getNombreCompleto());
                            muestraPorCurp.add(m);
                        }
                    }
                } else {
                    sinRegistro++;
                    if (muestraSinRegistro.size() < 30) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("noControl", ncOrig);
                        m.put("curp", b.getCurp());
                        m.put("nombre", b.getNombreCompleto());
                        m.put("semestre", b.getSemestre());
                        m.put("grupo", b.getGrupo());
                        m.put("carrera", b.getCarrera());
                        muestraSinRegistro.add(m);
                    }
                }

                if (existentes.containsKey(normalizarClave(b.getNoControl()) + "::" + b.getPeriodo())) {
                    boletasExistentes++;
                }
            }

            List<Map<String, Object>> muestraSistemaSinBoleta = new ArrayList<>();
            int alumnosSistemaSinBoleta = 0;
            for (AlumnoIndexEntry al : indice.todos) {
                if (al.id != null && !alumnosConBoletaIds.contains(al.id)) {
                    alumnosSistemaSinBoleta++;
                    if (muestraSistemaSinBoleta.size() < 30) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("ncontrol", al.ncontrol);
                        m.put("curp", al.curp);
                        m.put("nombre", al.nombreCompleto);
                        m.put("grado", al.grado);
                        m.put("grupo", al.grupo);
                        muestraSistemaSinBoleta.add(m);
                    }
                }
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("ok", true);
            resp.put("periodoDetectado", res.getPeriodoDetectado());
            resp.put("totalFilas", res.getTotalFilas());
            resp.put("filasInvalidas", res.getFilasInvalidas());
            resp.put("advertencias", res.getAdvertencias());
            resp.put("totalBoletasArchivo", res.getBoletas().size());
            resp.put("totalAlumnosSistema", indice.todos.size());
            resp.put("coincidenPorNcontrol", coincidenNcontrol);
            resp.put("coincidenPorCurp", coincidenCurp);
            resp.put("totalVinculados", coincidenNcontrol + coincidenCurp);
            resp.put("sinRegistroEnAlumnos", sinRegistro);
            resp.put("boletasExistentesEnPeriodo", boletasExistentes);
            resp.put("alumnosSistemaSinBoleta", alumnosSistemaSinBoleta);
            resp.put("muestraPorCurp", muestraPorCurp);
            resp.put("muestraSinRegistro", muestraSinRegistro);
            resp.put("muestraSistemaSinBoleta", muestraSistemaSinBoleta);
            return ResponseEntity.ok(resp);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Error validando el archivo: " + ex.getMessage()));
        }
    }

    @PostMapping("/importar-sabana")
    public ResponseEntity<?> importarSabana(
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(value = "periodo", required = false) String periodoOverride,
            @RequestParam(value = "soloVinculados", required = false, defaultValue = "false") boolean soloVinculados,
            @RequestParam(value = "sincronizarPorCurp", required = false, defaultValue = "true") boolean sincronizarPorCurp,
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

            IndiceAlumnos indice = construirIndiceAlumnos();
            Map<String, Alumno> alumnosPorId = new HashMap<>();
            for (Alumno al : alumnoRepository.findAll()) {
                if (al.getId() != null) alumnosPorId.put(al.getId(), al);
            }

            Map<String, BoletaSemestral> existentesPorClave = new HashMap<>();
            Set<String> periodosVistos = res.getBoletas().stream()
                    .map(BoletaSemestral::getPeriodo)
                    .filter(this::noVacio)
                    .collect(Collectors.toSet());
            for (String per : periodosVistos) {
                for (BoletaSemestral ex : boletaRepository.findByPeriodo(per)) {
                    existentesPorClave.put(normalizarClave(ex.getNoControl()) + "::" + ex.getPeriodo(), ex);
                }
            }

            List<BoletaSemestral> porGuardar = new ArrayList<>();
            List<Alumno> alumnosActualizados = new ArrayList<>();
            int vinculados = 0;
            int sinRegistro = 0;
            int omitidasSinAlumno = 0;

            for (BoletaSemestral nueva : res.getBoletas()) {
                AlumnoIndexEntry match = emparejarBoletaConIndice(nueva, indice, sincronizarPorCurp);
                if (match != null) {
                    vinculados++;
                } else {
                    sinRegistro++;
                    if (soloVinculados) {
                        omitidasSinAlumno++;
                        continue;
                    }
                }

                BoletaSemestral existente = existentesPorClave.get(normalizarClave(nueva.getNoControl()) + "::" + nueva.getPeriodo());
                if (existente != null) {
                    nueva.setId(existente.getId());
                }
                porGuardar.add(nueva);

                if (match != null && match.id != null && nueva.getPromedioGeneral() != null) {
                    Alumno al = alumnosPorId.get(match.id);
                    if (al != null) {
                        al.setPromedio(nueva.getPromedioGeneral());
                        alumnosActualizados.add(al);
                    }
                }
            }

            if (!porGuardar.isEmpty()) {
                boletaRepository.saveAll(porGuardar);
            }
            if (!alumnosActualizados.isEmpty()) {
                alumnoRepository.saveAll(alumnosActualizados);
            }

            ImportacionSabana aud = new ImportacionSabana();
            aud.setNombreArchivo(archivo.getOriginalFilename());
            aud.setPeriodo(res.getPeriodoDetectado());
            aud.setSubidoPor(auth != null ? auth.getName() : "ADMIN");
            aud.setFechaImportacion(LocalDateTime.now().format(TS_FMT));
            aud.setTotalFilas(res.getTotalFilas());
            aud.setTotalAlumnos(porGuardar.size());
            aud.setTotalMaterias(porGuardar.stream().mapToInt(b -> b.getMaterias().size()).sum());
            aud.setAlumnosVinculadosEnSistema(vinculados);
            aud.setAlumnosSinRegistroEnSistema(soloVinculados ? 0 : sinRegistro);
            importacionRepository.save(aud);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", true);
            body.put("periodo", res.getPeriodoDetectado());
            body.put("totalFilas", res.getTotalFilas());
            body.put("filasInvalidas", res.getFilasInvalidas());
            body.put("totalAlumnos", porGuardar.size());
            body.put("totalMaterias", aud.getTotalMaterias());
            body.put("alumnosVinculadosEnSistema", vinculados);
            body.put("alumnosSinRegistroEnSistema", sinRegistro);
            body.put("boletasOmitidasSinAlumno", omitidasSinAlumno);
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
                .filter(this::noVacio)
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
            @RequestParam(required = false) String vinculacion,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean soloEnRiesgo,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "50") int pageSize) {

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
        String vincUpper = vinculacion != null ? vinculacion.trim().toUpperCase(Locale.ROOT) : "";

        List<BoletaSemestral> filtradas = base.stream().filter(b -> {
            if (noVacio(turno) && !turno.trim().equalsIgnoreCase(safe(b.getTurno()))) return false;
            if (noVacio(semestre) && !semestre.trim().equalsIgnoreCase(safe(b.getSemestre()))) return false;
            if (noVacio(grupo) && !grupo.trim().equalsIgnoreCase(safe(b.getGrupo()))) return false;
            if (noVacio(carrera) && !carrera.trim().equalsIgnoreCase(safe(b.getCarrera()))) return false;
            if (soloEnRiesgo && b.getMateriasReprobadas() <= 0) return false;
            if ("VINCULADOS".equals(vincUpper) && !b.isVinculadoAlumno()) return false;
            if ("SIN_REGISTRO".equals(vincUpper) && b.isVinculadoAlumno()) return false;
            if (!qLower.isEmpty()) {
                String haystack = (safe(b.getNoControl()) + " " + safe(b.getNombreCompleto()) + " " + safe(b.getCurp()) + " " + safe(b.getGrupo()))
                        .toLowerCase(Locale.ROOT);
                if (!haystack.contains(qLower)) return false;
            }
            return true;
        }).sorted(Comparator.comparing((BoletaSemestral b) -> safe(b.getGrupo()))
                .thenComparing(b -> safe(b.getNombreCompleto()))).collect(Collectors.toList());

        long enRiesgo = filtradas.stream().filter(b -> b.getMateriasReprobadas() > 0).count();
        long totalVinculados = filtradas.stream().filter(BoletaSemestral::isVinculadoAlumno).count();
        long totalSinRegistro = filtradas.size() - totalVinculados;

        OptionalDouble avg = filtradas.stream()
                .map(BoletaSemestral::getPromedioGeneral)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .average();

        int safePageSize = Math.max(10, Math.min(pageSize, 200));
        int totalPages = Math.max(1, (int) Math.ceil((double) filtradas.size() / safePageSize));
        int safePage = Math.max(1, Math.min(page, totalPages));
        int fromIdx = (safePage - 1) * safePageSize;
        int toIdx = Math.min(fromIdx + safePageSize, filtradas.size());

        List<Map<String, Object>> items = filtradas.subList(fromIdx, toIdx).stream()
                .map(this::resumenBoletaDto)
                .collect(Collectors.toList());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("periodoActivo", periodoActivo);
        resp.put("periodos", periodos);
        resp.put("totalAlumnos", filtradas.size());
        resp.put("alumnosEnRiesgo", enRiesgo);
        resp.put("totalVinculados", totalVinculados);
        resp.put("totalSinRegistro", totalSinRegistro);
        resp.put("promedioPlantel", avg.isPresent() ? Math.round(avg.getAsDouble() * 10.0) / 10.0 : null);
        resp.put("turnos", turnosDisponibles);
        resp.put("semestres", semestresDisponibles);
        resp.put("grupos", gruposDisponibles);
        resp.put("carreras", carrerasDisponibles);
        resp.put("page", safePage);
        resp.put("pageSize", safePageSize);
        resp.put("totalPages", totalPages);
        resp.put("boletas", items);
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/alumno/{noControl}")
    public ResponseEntity<List<BoletaSemestral>> obtenerPorAlumno(@PathVariable String noControl) {
        if (noControl == null || noControl.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(buscarBoletasDeAlumno(noControl));
    }

    @GetMapping("/alumno/{noControl}/boleta.pdf")
    public ResponseEntity<byte[]> descargarBoletaPdf(
            @PathVariable String noControl,
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false, defaultValue = "false") boolean inline) {
        if (noControl == null || noControl.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        List<BoletaSemestral> boletas = buscarBoletasDeAlumno(noControl);
        Optional<BoletaSemestral> boletaOpt = (periodo != null && !periodo.isBlank())
                ? boletas.stream().filter(b -> periodo.trim().equalsIgnoreCase(safe(b.getPeriodo()))).findFirst()
                : boletas.stream().findFirst();

        if (boletaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        String ncClean = normalizarClave(boletaOpt.get().getNoControl());
        Optional<Alumno> alOpt = alumnoRepository.findFirstByNcontrolOrMatricula(ncClean, ncClean);
        if (alOpt.isEmpty()) {
            String ncParam = normalizarClave(noControl);
            if (!ncParam.equals(ncClean)) {
                alOpt = alumnoRepository.findFirstByNcontrolOrMatricula(ncParam, ncParam);
            }
        }
        byte[] pdf = boletaPdfService.generarBoletaPdf(boletaOpt.get(), alOpt.orElse(null));
        String cleanFile = "Boleta_" + ncClean + ".pdf";
        String disp = (inline ? "inline" : "attachment") + "; filename=\"" + cleanFile + "\"";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disp)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, no-cache, must-revalidate")
                .body(pdf);
    }

    @GetMapping("/buscar-alumno/{noControl}")
    public ResponseEntity<?> buscarAlumnoParaBoleta(@PathVariable String noControl) {
        if (!noVacio(noControl)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Número de control requerido."));
        }
        String nc = normalizarClave(noControl);
        String ncSinCeros = nc.replaceFirst("^0+(?!$)", "");
        IndiceAlumnos indice = construirIndiceAlumnos();
        AlumnoIndexEntry match = indice.porNcontrol.get(nc);
        if (match == null && !ncSinCeros.isEmpty()) {
            match = indice.porNcontrol.get(ncSinCeros);
        }
        if (match == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("encontrado", false, "error", "No se encontró el número de control en Alumnos."));
        }
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("encontrado", true);
        resp.put("ncontrol", match.ncontrol);
        resp.put("nombreCompleto", match.nombreCompleto);
        resp.put("curp", match.curp);
        resp.put("carrera", match.especialidad);
        resp.put("semestre", match.grado);
        resp.put("grupo", match.grupo);
        resp.put("turno", match.turno);
        return ResponseEntity.ok(resp);
    }

    // ─── CRUD de Boletas Individuales y Eliminación Masiva ───────────────────────

    @GetMapping("/{id}")
    public ResponseEntity<BoletaSemestral> obtenerPorId(@PathVariable String id) {
        return boletaRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> crearBoleta(@RequestBody BoletaSemestral payload) {
        if (payload == null || !noVacio(payload.getNoControl()) || !noVacio(payload.getPeriodo())) {
            return ResponseEntity.badRequest().body(Map.of("error", "El Número de Control y el Periodo son obligatorios."));
        }
        String nc = normalizarClave(payload.getNoControl());
        String periodo = payload.getPeriodo().trim();

        if (boletaRepository.findFirstByNoControlAndPeriodo(nc, periodo).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ya existe una boleta para ese alumno en el periodo '" + periodo + "'. Edítala en la tabla."));
        }

        payload.setId(null);
        payload.setNoControl(nc);
        payload.setPeriodo(periodo);
        if (noVacio(payload.getCurp())) {
            payload.setCurp(normalizarClave(payload.getCurp()));
        }
        if (noVacio(payload.getGrupo())) {
            payload.setGrupo(payload.getGrupo().trim().toUpperCase(Locale.ROOT));
        }
        if (!noVacio(payload.getSubsistema())) {
            payload.setSubsistema("DIRECCIÓN GENERAL DE EDUCACIÓN TECNOLÓGICA INDUSTRIAL Y DE SERVICIOS");
        }
        if (!noVacio(payload.getModalidad())) {
            payload.setModalidad("BT");
        }
        payload.setFechaCorte(LocalDateTime.now().format(CORTE_FMT));
        normalizarMaterias(payload.getMaterias());
        SabanaSiseemsParserService.recalcularResumenBoleta(payload);

        IndiceAlumnos indice = construirIndiceAlumnos();
        AlumnoIndexEntry match = emparejarBoletaConIndice(payload, indice, false);
        if (match != null) {
            if (!noVacio(payload.getNombreCompleto())) payload.setNombreCompleto(match.nombreCompleto);
            if (!noVacio(payload.getCurp())) payload.setCurp(match.curp);
            if (!noVacio(payload.getCarrera())) payload.setCarrera(match.especialidad);
            if (!noVacio(payload.getSemestre())) payload.setSemestre(match.grado);
            if (!noVacio(payload.getGrupo())) payload.setGrupo(match.grupo);
            if (!noVacio(payload.getTurno())) payload.setTurno(match.turno);
        }
        if (!noVacio(payload.getGeneracion())) {
            String genInf = BoletaPdfService.resolverGeneracion(null, payload.getNoControl());
            if (!genInf.isEmpty()) payload.setGeneracion(genInf);
        }
        BoletaSemestral guardada = boletaRepository.save(payload);
        actualizarPromedioAlumno(match, guardada.getPromedioGeneral());
        return ResponseEntity.status(HttpStatus.CREATED).body(guardada);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> actualizarBoleta(@PathVariable String id, @RequestBody BoletaSemestral payload) {
        Optional<BoletaSemestral> opt = boletaRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (payload == null || !noVacio(payload.getNoControl()) || !noVacio(payload.getPeriodo())) {
            return ResponseEntity.badRequest().body(Map.of("error", "El Número de Control y el Periodo son obligatorios."));
        }

        String nc = normalizarClave(payload.getNoControl());
        String periodo = payload.getPeriodo().trim();

        Optional<BoletaSemestral> duplicado = boletaRepository.findFirstByNoControlAndPeriodo(nc, periodo);
        if (duplicado.isPresent() && !id.equals(duplicado.get().getId())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ya existe otra boleta para ese alumno en el mismo periodo."));
        }

        BoletaSemestral actual = opt.get();
        actual.setNoControl(nc);
        actual.setPeriodo(periodo);
        actual.setNombreCompleto(safe(payload.getNombreCompleto()).trim().toUpperCase(Locale.ROOT));
        actual.setCurp(normalizarClave(payload.getCurp()));
        actual.setCarrera(safe(payload.getCarrera()).trim());
        actual.setTurno(safe(payload.getTurno()).trim().toUpperCase(Locale.ROOT));
        actual.setSemestre(safe(payload.getSemestre()).trim());
        actual.setGrupo(safe(payload.getGrupo()).trim().toUpperCase(Locale.ROOT));
        String genVal = safe(payload.getGeneracion()).trim();
        if (genVal.isEmpty()) {
            genVal = BoletaPdfService.resolverGeneracion(null, nc);
        }
        actual.setGeneracion(genVal);
        if (noVacio(payload.getPlantel())) actual.setPlantel(payload.getPlantel().trim());
        if (noVacio(payload.getClvCentro())) actual.setClvCentro(payload.getClvCentro().trim().toUpperCase(Locale.ROOT));
        actual.setFechaCorte(LocalDateTime.now().format(CORTE_FMT));

        List<MateriaCalificacion> mats = payload.getMaterias() != null ? payload.getMaterias() : new ArrayList<>();
        normalizarMaterias(mats);
        actual.setMaterias(mats);
        SabanaSiseemsParserService.recalcularResumenBoleta(actual);

        IndiceAlumnos indice = construirIndiceAlumnos();
        AlumnoIndexEntry match = emparejarBoletaConIndice(actual, indice, false);
        BoletaSemestral guardada = boletaRepository.save(actual);
        actualizarPromedioAlumno(match, guardada.getPromedioGeneral());
        return ResponseEntity.ok(guardada);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminarBoleta(@PathVariable String id) {
        if (!boletaRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        boletaRepository.deleteById(id);
        return ResponseEntity.ok(Map.of("ok", true, "id", id));
    }

    @DeleteMapping("/periodo")
    public ResponseEntity<?> eliminarPorPeriodo(
            @RequestParam("periodo") String periodo,
            @RequestParam(required = false) String grupo,
            @RequestParam(required = false) String turno,
            @RequestParam(required = false) String semestre,
            @RequestParam(required = false, defaultValue = "false") boolean soloSinAlumno) {
        if (!noVacio(periodo)) {
            return ResponseEntity.badRequest().body(Map.of("error", "El periodo es obligatorio para eliminar."));
        }
        String periodoTrim = periodo.trim();
        List<BoletaSemestral> candidatas = boletaRepository.findByPeriodo(periodoTrim);

        List<BoletaSemestral> aEliminar = candidatas.stream().filter(b -> {
            if (noVacio(grupo) && !grupo.trim().equalsIgnoreCase(safe(b.getGrupo()))) return false;
            if (noVacio(turno) && !turno.trim().equalsIgnoreCase(safe(b.getTurno()))) return false;
            if (noVacio(semestre) && !semestre.trim().equalsIgnoreCase(safe(b.getSemestre()))) return false;
            if (soloSinAlumno && b.isVinculadoAlumno()) return false;
            return true;
        }).collect(Collectors.toList());

        if (!aEliminar.isEmpty()) {
            boletaRepository.deleteAll(aEliminar);
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "periodo", periodoTrim,
                "eliminadas", aEliminar.size()
        ));
    }

    // ─── Helpers de Índice, Emparejamiento y Fallback ────────────────────────────

    public IndiceAlumnos construirIndiceAlumnos() {
        IndiceAlumnos indice = new IndiceAlumnos();
        if (mongoTemplate != null) {
            try {
                List<Document> docs = mongoTemplate.findAll(Document.class, "alumnos");
                for (Document doc : docs) {
                    String id = doc.get("_id") != null ? String.valueOf(doc.get("_id")) : null;
                    String nc = extraerValorTextoId(doc.get("ncontrol"));
                    String mat = extraerValorTextoId(doc.get("matricula"));
                    if (nc.isEmpty()) nc = mat;
                    if (mat.isEmpty()) mat = nc;
                    String curp = normalizarClave(doc.getString("curp"));
                    String nom = construirNombreDesdeDoc(doc);
                    String grado = doc.get("grado") != null ? String.valueOf(doc.get("grado")).trim() : "";
                    String grupo = doc.get("grupo") != null ? String.valueOf(doc.get("grupo")).trim().toUpperCase(Locale.ROOT) : "";
                    String esp = doc.get("especialidad") != null ? String.valueOf(doc.get("especialidad")).trim() : "";
                    String turno = doc.get("turno") != null ? String.valueOf(doc.get("turno")).trim().toUpperCase(Locale.ROOT) : "";

                    AlumnoIndexEntry entry = new AlumnoIndexEntry(id, nc, mat, curp, nom, grado, grupo, esp, turno);
                    registrarEnIndice(indice, entry);
                }
                if (!indice.todos.isEmpty()) {
                    return indice;
                }
            } catch (Exception ignored) {}
        }

        for (Alumno al : alumnoRepository.findAll()) {
            String nc = normalizarClave(al.getNcontrol());
            String mat = normalizarClave(al.getMatricula());
            if (nc.isEmpty()) nc = mat;
            if (mat.isEmpty()) mat = nc;
            String curp = normalizarClave(al.getCurp());
            String nom = construirNombreDesdeAlumno(al);
            AlumnoIndexEntry entry = new AlumnoIndexEntry(
                    al.getId(), nc, mat, curp, nom,
                    safe(al.getGrado()),
                    safe(al.getGrupo()).toUpperCase(Locale.ROOT),
                    safe(al.getEspecialidad()),
                    safe(al.getTurno()).toUpperCase(Locale.ROOT)
            );
            registrarEnIndice(indice, entry);
        }
        return indice;
    }

    private void registrarEnIndice(IndiceAlumnos indice, AlumnoIndexEntry entry) {
        indice.todos.add(entry);
        if (!entry.ncontrol.isEmpty()) {
            indice.porNcontrol.putIfAbsent(entry.ncontrol, entry);
            String sinCeros = entry.ncontrol.replaceFirst("^0+(?!$)", "");
            indice.porNcontrol.putIfAbsent(sinCeros, entry);
        }
        if (!entry.matricula.isEmpty()) {
            indice.porNcontrol.putIfAbsent(entry.matricula, entry);
            String sinCeros = entry.matricula.replaceFirst("^0+(?!$)", "");
            indice.porNcontrol.putIfAbsent(sinCeros, entry);
        }
        if (entry.curp.length() >= 10) {
            indice.porCurp.putIfAbsent(entry.curp, entry);
        }
    }

    public AlumnoIndexEntry emparejarBoletaConIndice(BoletaSemestral boleta, IndiceAlumnos indice, boolean sincronizarPorCurp) {
        String nc = normalizarClave(boleta.getNoControl());
        String ncSinCeros = nc.replaceFirst("^0+(?!$)", "");
        AlumnoIndexEntry match = indice.porNcontrol.get(nc);
        if (match == null && !ncSinCeros.isEmpty()) {
            match = indice.porNcontrol.get(ncSinCeros);
        }

        if (match != null) {
            boleta.setVinculadoAlumno(true);
            boleta.setTipoCoincidencia("NCONTROL");
            boleta.setAlumnoId(match.id);
            return match;
        }

        String curp = normalizarClave(boleta.getCurp());
        if (curp.length() >= 10) {
            match = indice.porCurp.get(curp);
            if (match != null) {
                boleta.setVinculadoAlumno(true);
                boleta.setTipoCoincidencia("CURP");
                boleta.setAlumnoId(match.id);
                if (!noVacio(boleta.getNoControlSiseems())) {
                    boleta.setNoControlSiseems(nc);
                }
                if (sincronizarPorCurp && !match.ncontrol.isEmpty()) {
                    boleta.setNoControl(match.ncontrol);
                }
                return match;
            }
        }

        boleta.setVinculadoAlumno(false);
        boleta.setTipoCoincidencia("NINGUNA");
        boleta.setAlumnoId(null);
        return null;
    }

    private List<BoletaSemestral> buscarBoletasDeAlumno(String noControl) {
        String nc = normalizarClave(noControl);
        List<BoletaSemestral> boletas = boletaRepository.findByNoControlOrderByPeriodoDesc(nc);
        if (!boletas.isEmpty()) {
            return boletas;
        }
        Optional<Alumno> alOpt = alumnoRepository.findFirstByNcontrolOrMatricula(nc, nc);
        if (alOpt.isPresent() && noVacio(alOpt.get().getCurp())) {
            return boletaRepository.findByCurpOrderByPeriodoDesc(normalizarClave(alOpt.get().getCurp()));
        }
        return boletas;
    }

    private void actualizarPromedioAlumno(AlumnoIndexEntry match, Double promedio) {
        if (match == null || match.id == null || promedio == null) return;
        alumnoRepository.findById(match.id).ifPresent(al -> {
            al.setPromedio(promedio);
            alumnoRepository.save(al);
        });
    }

    private void normalizarMaterias(List<MateriaCalificacion> materias) {
        if (materias == null) return;
        for (MateriaCalificacion m : materias) {
            m.setClaveMateria(safe(m.getClaveMateria()).trim());
            m.setNombreAsignatura(safe(m.getNombreAsignatura()).trim());
            m.setNombreDocente(safe(m.getNombreDocente()).trim());
            m.setParcial1(safe(m.getParcial1()).trim().toUpperCase(Locale.ROOT));
            m.setParcial2(safe(m.getParcial2()).trim().toUpperCase(Locale.ROOT));
            m.setParcial3(safe(m.getParcial3()).trim().toUpperCase(Locale.ROOT));
            m.setCalificacionFinal(safe(m.getCalificacionFinal()).trim().toUpperCase(Locale.ROOT));
            m.setAsistencia1(safe(m.getAsistencia1()).trim());
            m.setAsistencia2(safe(m.getAsistencia2()).trim());
            m.setAsistencia3(safe(m.getAsistencia3()).trim());
            m.setTipoAcreditacion(safe(m.getTipoAcreditacion()).trim().toUpperCase(Locale.ROOT));
        }
    }

    private String extraerValorTextoId(Object val) {
        if (val == null) return "";
        if (val instanceof Number num) {
            return normalizarClave(String.valueOf(num.longValue()));
        }
        return normalizarClave(String.valueOf(val));
    }

    private String construirNombreDesdeDoc(Document doc) {
        String nom = safe(doc.getString("nombre"));
        String pat = doc.getString("apepat") != null ? doc.getString("apepat") : safe(doc.getString("primerApellido"));
        String mat = doc.getString("apemat") != null ? doc.getString("apemat") : safe(doc.getString("segundoApellido"));
        String apellidos = (safe(pat) + " " + safe(mat)).trim();
        String full = apellidos.isEmpty() ? nom : (apellidos + " " + nom);
        return full.replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    private String construirNombreDesdeAlumno(Alumno al) {
        String nom = safe(al.getNombre());
        String pat = safe(al.getPrimerApellido());
        String mat = safe(al.getSegundoApellido());
        String apellidos = (pat + " " + mat).trim();
        String full = apellidos.isEmpty() ? nom : (apellidos + " " + nom);
        return full.replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizarClave(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    private Map<String, Object> resumenBoletaDto(BoletaSemestral b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("noControl", b.getNoControl());
        m.put("curp", b.getCurp());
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
        m.put("vinculadoAlumno", b.isVinculadoAlumno());
        m.put("tipoCoincidencia", b.getTipoCoincidencia());
        return m;
    }

    private boolean noVacio(String s) {
        return s != null && !s.isBlank();
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
