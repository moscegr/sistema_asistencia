package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.config.ImageOptimizer;
import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.EventoCalendario;
import com.cbtis134.sistema.model.PadreFamilia;
import com.cbtis134.sistema.model.RegistroDiario;
import com.cbtis134.sistema.repository.BoletaSemestralRepository;
import com.cbtis134.sistema.repository.EventoCalendarioRepository;
import com.cbtis134.sistema.repository.PadreFamiliaRepository;
import com.cbtis134.sistema.repository.RegistroDiarioRepository;
import com.cbtis134.sistema.service.BoletaPdfService;
import com.cbtis134.sistema.service.PadreFamiliaService;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/padre")
public class PadrePortalController {

    @Autowired
    private PadreFamiliaService padreService;

    @Autowired
    private PadreFamiliaRepository padreRepository;

    @Autowired
    private BoletaSemestralRepository boletaRepository;

    @Autowired
    private RegistroDiarioRepository registroDiarioRepository;

    @Autowired
    private EventoCalendarioRepository calendarioRepository;

    @Autowired
    private BoletaPdfService boletaPdfService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    @PostMapping("/registro")
    public ResponseEntity<?> registrar(
            @RequestBody Map<String, String> body,
            HttpServletRequest request,
            HttpServletResponse response) {
        try {
            PadreFamilia creado = padreService.registrarPadre(
                    body.get("telefono"),
                    body.get("ncontrol"),
                    body.get("curp"),
                    body.get("password"),
                    body.get("nombre")
            );

            // Auto-login inmediato en Spring Security 6 al registrarse exitosamente
            UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    creado.getTelefono(),
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_PADRE"))
            );
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authToken);
            SecurityContextHolder.setContext(context);
            if (request != null && response != null) {
                request.getSession(true);
                new HttpSessionSecurityContextRepository().saveContext(context, request, response);
            }
            padreService.actualizarUltimoAcceso(creado.getTelefono());

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("ok", true);
            resp.put("telefono", creado.getTelefono());
            resp.put("nombre", creado.getNombre());
            resp.put("hijosNcontrol", creado.getHijosNcontrol());
            resp.put("redirectUrl", "/padre/inicio");
            return ResponseEntity.status(HttpStatus.CREATED).body(resp);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No se pudo completar el registro. Intenta de nuevo."));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> obtenerPerfil(Authentication auth) {
        PadreFamilia padre = obtenerPadreAutenticado(auth);
        List<Map<String, Object>> hijos = new ArrayList<>();

        for (String nc : padre.getHijosNcontrol()) {
            Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(nc);
            List<BoletaSemestral> boletas = buscarBoletasHijo(nc, alOpt);
            BoletaSemestral boletaReciente = boletas.isEmpty() ? null : boletas.get(0);

            Map<String, Object> h = new LinkedHashMap<>();
            h.put("ncontrol", nc);
            h.put("fotoUrl", "/api/padre/hijos/" + nc + "/foto");

            if (alOpt.isPresent()) {
                Alumno al = alOpt.get();
                h.put("nombreCompleto", construirNombreAlumno(al));
                h.put("especialidad", al.getEspecialidad());
                h.put("grado", al.getGrado());
                h.put("grupo", al.getGrupo());
                h.put("turno", al.getTurno());
                h.put("estatus", al.getEstatus());
                h.put("colorSemaforo", al.getColor_semaforo() != null ? al.getColor_semaforo() : "Verde");
                h.put("promedio", boletaReciente != null && boletaReciente.getPromedioGeneral() != null
                        ? boletaReciente.getPromedioGeneral() : al.getPromedio());
            } else if (boletaReciente != null) {
                h.put("nombreCompleto", boletaReciente.getNombreCompleto());
                h.put("especialidad", boletaReciente.getCarrera());
                h.put("grado", boletaReciente.getSemestre());
                h.put("grupo", boletaReciente.getGrupo());
                h.put("turno", boletaReciente.getTurno());
                h.put("estatus", "Activo");
                h.put("colorSemaforo", "Verde");
                h.put("promedio", boletaReciente.getPromedioGeneral());
            } else {
                h.put("nombreCompleto", nc);
                h.put("colorSemaforo", "Verde");
            }
            h.put("materiasReprobadas", boletaReciente != null ? boletaReciente.getMateriasReprobadas() : 0);
            h.put("periodoReciente", boletaReciente != null ? boletaReciente.getPeriodo() : null);
            hijos.add(h);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", padre.getId());
        resp.put("telefono", padre.getTelefono());
        resp.put("nombre", padre.getNombre());
        resp.put("ultimoAcceso", padre.getUltimoAcceso());
        resp.put("hijos", hijos);
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/hijos/vincular")
    public ResponseEntity<?> vincularHijo(@RequestBody Map<String, String> body, Authentication auth) {
        try {
            PadreFamilia actualizado = padreService.vincularHijo(
                    auth.getName(),
                    body.get("ncontrol"),
                    body.get("curp")
            );
            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "hijosNcontrol", actualizado.getHijosNcontrol()
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/cambiar-password")
    public ResponseEntity<?> cambiarPassword(@RequestBody Map<String, String> body, Authentication auth) {
        PadreFamilia padre = obtenerPadreAutenticado(auth);
        String actual = body.get("passwordActual");
        String nueva = body.get("passwordNueva");

        if (actual == null || !passwordEncoder.matches(actual, padre.getPassword())) {
            return ResponseEntity.badRequest().body(Map.of("error", "La contraseña actual es incorrecta."));
        }
        if (nueva == null || nueva.length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("error", "La nueva contraseña debe tener al menos 8 caracteres."));
        }

        padre.setPassword(passwordEncoder.encode(nueva));
        padreRepository.save(padre);
        return ResponseEntity.ok(Map.of("ok", true, "mensaje", "Contraseña actualizada correctamente."));
    }

    @GetMapping("/hijos/{ncontrol}/expediente")
    public ResponseEntity<?> obtenerExpedienteHijo(@PathVariable String ncontrol, Authentication auth) {
        PadreFamilia padre = obtenerPadreAutenticado(auth);
        padreService.verificarPertenenciaHijo(padre, ncontrol);

        String nc = CalificacionAdminController.normalizarClave(ncontrol);
        Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(nc);
        List<BoletaSemestral> boletas = buscarBoletasHijo(nc, alOpt);

        Map<String, Object> alumnoDto = new LinkedHashMap<>();
        alumnoDto.put("ncontrol", nc);
        alumnoDto.put("fotoUrl", "/api/padre/hijos/" + nc + "/foto");
        if (alOpt.isPresent()) {
            Alumno al = alOpt.get();
            alumnoDto.put("nombreCompleto", construirNombreAlumno(al));
            alumnoDto.put("curp", al.getCurp());
            alumnoDto.put("especialidad", al.getEspecialidad());
            alumnoDto.put("grado", al.getGrado());
            alumnoDto.put("grupo", al.getGrupo());
            alumnoDto.put("turno", al.getTurno());
            alumnoDto.put("estatus", al.getEstatus());
            alumnoDto.put("colorSemaforo", al.getColor_semaforo() != null ? al.getColor_semaforo() : "Verde");
            alumnoDto.put("padecimientos", al.getPadecimientos_registrados() != null ? al.getPadecimientos_registrados() : List.of());
            alumnoDto.put("qrTexto", (al.getQrCode() != null && !al.getQrCode().isBlank()) ? al.getQrCode() : nc);
            alumnoDto.put("nombreTutor", al.getNombretutor());
            alumnoDto.put("teltutor", al.getTeltutor());
            alumnoDto.put("fechaUltimaAsistencia", al.getFecha_ultima_asistencia());
        } else if (!boletas.isEmpty()) {
            BoletaSemestral b = boletas.get(0);
            alumnoDto.put("nombreCompleto", b.getNombreCompleto());
            alumnoDto.put("curp", b.getCurp());
            alumnoDto.put("especialidad", b.getCarrera());
            alumnoDto.put("grado", b.getSemestre());
            alumnoDto.put("grupo", b.getGrupo());
            alumnoDto.put("turno", b.getTurno());
            alumnoDto.put("estatus", "Activo");
            alumnoDto.put("colorSemaforo", "Verde");
            alumnoDto.put("padecimientos", List.of());
            alumnoDto.put("qrTexto", nc);
        }

        List<RegistroDiario> registros = registroDiarioRepository.findByMatricula(nc).stream()
                .sorted(Comparator.comparing((RegistroDiario r) -> r.getFecha() != null ? r.getFecha() : "").reversed())
                .limit(120)
                .collect(Collectors.toList());

        List<Map<String, Object>> pases = consultarColeccionPorAlumno("pases_salida", "matricula", "id_alumno", nc,
                List.of("_id", "folio_pase", "fecha", "hora_salida", "hora", "motivo", "estatus_vigencia", "autorizado_por", "es_grupal", "grado", "grupo", "especialidad"));
        List<Map<String, Object>> justificantes = consultarColeccionPorAlumno("justificantes", "id_alumno", "matricula", nc,
                List.of("_id", "folio_justificante", "inasistencia_dia", "tipo_inasistencia", "fecha_inicio", "fecha_fin", "inasistencia_texto", "prefijo_fecha", "fecha_expedicion", "fecha_emision", "fecha", "motivo_detalle", "motivo", "grado", "grupo", "especialidad"));
        List<Map<String, Object>> incidencias = consultarColeccionPorAlumno("incidencias", "id_alumno", "matricula", nc,
                List.of("_id", "folio_incidencia", "ciclo", "faltas_checklist", "descripcion_detallada", "descripcion_hechos", "motivo", "observaciones", "compromisos_acuerdos", "sancion", "medida_formativa", "fecha", "fecha_registro", "grado", "grupo", "especialidad", "turno", "tutor", "nombretutor", "nombre_tutor"));

        List<EventoCalendario> eventos = calendarioRepository.findAll().stream()
                .sorted(Comparator.comparing((EventoCalendario e) -> e.getStart() != null ? e.getStart() : "").reversed())
                .limit(20)
                .collect(Collectors.toList());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("alumno", alumnoDto);
        resp.put("plantelConfig", obtenerConfigPlantelPublicaDocumentos());
        resp.put("boletas", boletas);
        resp.put("registrosDiarios", registros);
        resp.put("pases", pases);
        resp.put("justificantes", justificantes);
        resp.put("incidencias", incidencias);
        resp.put("eventosCalendario", eventos);
        return ResponseEntity.ok(resp);
    }

    private Map<String, Object> obtenerConfigPlantelPublicaDocumentos() {
        Map<String, Object> cfg = new LinkedHashMap<>();
        if (mongoTemplate != null) {
            try {
                Document doc = mongoTemplate.findById("sistema", Document.class, "configuracion");
                if (doc != null) {
                    for (String k : List.of(
                            "nombre_plantel", "nombre_oficial_plantel", "cct_escuela", "cct_plantel",
                            "ciudad_plantel", "responsable_orientacion", "slogan_plantel",
                            "direccion_plantel", "telefono_escuela")) {
                        if (doc.containsKey(k) && doc.get(k) != null) {
                            cfg.put(k, doc.get(k));
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        cfg.putIfAbsent("nombre_plantel", "CBTis 134");
        cfg.putIfAbsent("nombre_oficial_plantel", "Centro de Bachillerato Tecnológico Industrial y de Servicios No. 134");
        cfg.putIfAbsent("cct_escuela", "12DCT0001L");
        cfg.putIfAbsent("cct_plantel", "12DCT0001L");
        cfg.putIfAbsent("ciudad_plantel", "Chilpancingo de los Bravo, Guerrero");
        cfg.putIfAbsent("responsable_orientacion", "Orientación Educativa");
        cfg.putIfAbsent("slogan_plantel", "\"PORQUE EL PRESTIGIO SE GANA CON ESFUERZO, SOMOS CBTIS 134\"");
        cfg.putIfAbsent("direccion_plantel", "Carretera Nacional México-Acapulco, km. 275.5, Col. Salubridad, Chilpancingo, Gro.");
        cfg.putIfAbsent("telefono_escuela", "7474723464");
        return cfg;
    }

    @GetMapping("/hijos/{ncontrol}/foto")
    public ResponseEntity<byte[]> obtenerFotoHijo(@PathVariable String ncontrol, Authentication auth) {
        PadreFamilia padre = obtenerPadreAutenticado(auth);
        padreService.verificarPertenenciaHijo(padre, ncontrol);

        String nc = ncontrol.trim().toUpperCase(Locale.ROOT);
        Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(nc);
        if (alOpt.isPresent()) {
            Alumno al = alOpt.get();
            String b64 = al.obtenerRespaldoBase64();
            if (b64 != null) {
                byte[] bytes = ImageOptimizer.decodificarBase64Seguro(b64);
                if (bytes != null && bytes.length > 0) {
                    MediaType mt = b64.startsWith("data:image/png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
                    return ResponseEntity.ok()
                            .contentType(mt)
                            .header(HttpHeaders.CACHE_CONTROL, "private, no-cache, must-revalidate")
                            .body(bytes);
                }
            }
            byte[] disco = leerFotoAlumnoEnDisco(nc, al.getFotoUrl());
            if (disco != null && disco.length > 0) {
                return ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_JPEG)
                        .header(HttpHeaders.CACHE_CONTROL, "private, no-cache, must-revalidate")
                        .body(disco);
            }
        }

        return servirAvatarPorDefecto();
    }

    @GetMapping("/hijos/{ncontrol}/boleta.pdf")
    public ResponseEntity<byte[]> descargarBoletaPdf(
            @PathVariable String ncontrol,
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false, defaultValue = "false") boolean inline,
            Authentication auth) {
        PadreFamilia padre = obtenerPadreAutenticado(auth);
        padreService.verificarPertenenciaHijo(padre, ncontrol);

        String nc = CalificacionAdminController.normalizarClave(ncontrol);
        Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(nc);
        List<BoletaSemestral> boletas = buscarBoletasHijo(nc, alOpt);
        Optional<BoletaSemestral> boletaOpt = (periodo != null && !periodo.isBlank())
                ? boletas.stream().filter(b -> periodo.trim().equalsIgnoreCase(b.getPeriodo())).findFirst()
                : boletas.stream().findFirst();

        if (boletaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        byte[] pdf = boletaPdfService.generarBoletaPdf(boletaOpt.get(), alOpt.orElse(null));
        String ncClean = CalificacionAdminController.normalizarClave(boletaOpt.get().getNoControl());
        if (ncClean.isEmpty()) {
            ncClean = nc;
        }
        String cleanFile = "Boleta_" + ncClean.replaceAll("[^A-Z0-9_-]", "") + ".pdf";
        String disp = (inline ? "inline" : "attachment") + "; filename=\"" + cleanFile + "\"";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disp)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, no-cache, must-revalidate")
                .body(pdf);
    }

    private List<BoletaSemestral> buscarBoletasHijo(String nc, Optional<Alumno> alOpt) {
        String ncNorm = CalificacionAdminController.normalizarClave(nc);
        List<BoletaSemestral> boletas = boletaRepository.findByNoControlOrderByPeriodoDesc(ncNorm);
        if (!boletas.isEmpty()) {
            return boletas;
        }
        if (alOpt.isPresent() && alOpt.get().getCurp() != null && !alOpt.get().getCurp().isBlank()) {
            String curpNorm = CalificacionAdminController.normalizarClave(alOpt.get().getCurp());
            return boletaRepository.findByCurpOrderByPeriodoDesc(curpNorm);
        }
        return boletas;
    }

    private PadreFamilia obtenerPadreAutenticado(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Autenticación requerida.");
        }
        String tel = PadreFamiliaService.normalizarTelefono10(auth.getName());
        if (tel == null) {
            throw new AccessDeniedException("Sesión de padre inválida.");
        }
        return padreRepository.findByTelefono(tel)
                .filter(PadreFamilia::isActivo)
                .orElseThrow(() -> new AccessDeniedException("Cuenta de padre no encontrada o inactiva."));
    }

    private String construirNombreAlumno(Alumno al) {
        StringBuilder sb = new StringBuilder();
        if (al.getNombre() != null) sb.append(al.getNombre().trim()).append(' ');
        if (al.getPrimerApellido() != null) sb.append(al.getPrimerApellido().trim()).append(' ');
        if (al.getSegundoApellido() != null) sb.append(al.getSegundoApellido().trim());
        return sb.toString().replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    private List<Map<String, Object>> consultarColeccionPorAlumno(
            String coleccion,
            String campo1,
            String campo2,
            String ncontrol,
            List<String> camposPermitidos) {
        if (mongoTemplate == null) return Collections.emptyList();
        try {
            Query q = new Query(new Criteria().orOperator(
                    Criteria.where(campo1).is(ncontrol),
                    Criteria.where(campo2).is(ncontrol),
                    Criteria.where("ncontrol").is(ncontrol)
            ));
            List<Document> docs = mongoTemplate.find(q, Document.class, coleccion);
            List<Map<String, Object>> salida = new ArrayList<>();
            for (Document doc : docs) {
                Map<String, Object> item = new LinkedHashMap<>();
                for (String c : camposPermitidos) {
                    if (doc.containsKey(c)) {
                        Object val = doc.get(c);
                        item.put(c, "_id".equals(c) && val != null ? String.valueOf(val) : val);
                    }
                }
                salida.add(item);
            }
            salida.sort((a, b) -> extraerFechaOrden(b).compareTo(extraerFechaOrden(a)));
            return salida;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private String extraerFechaOrden(Map<String, Object> doc) {
        if (doc == null) return "";
        for (String key : List.of("fecha", "fecha_expedicion", "fecha_emision", "fecha_registro", "inasistencia_dia")) {
            Object v = doc.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return "";
    }

    private byte[] leerFotoAlumnoEnDisco(String ncontrol, String fotoUrl) {
        List<String> candidatos = new ArrayList<>();
        if (fotoUrl != null && fotoUrl.startsWith("/uploads/alumnos/")) {
            String nombre = fotoUrl.substring("/uploads/alumnos/".length());
            int qIdx = nombre.indexOf('?');
            if (qIdx >= 0) nombre = nombre.substring(0, qIdx);
            if (!nombre.isBlank() && !nombre.contains("..") && !nombre.contains("/") && !nombre.contains("\\")) {
                candidatos.add(nombre);
            }
        }
        for (String ext : List.of(".jpg", ".png", ".jpeg", ".webp")) {
            candidatos.add(ncontrol + ext);
        }

        List<File> dirs = List.of(
                new File(ImageOptimizer.getUploadDir(), "alumnos"),
                new File("/app/uploads/alumnos"),
                new File(System.getProperty("user.dir"), "uploads/alumnos")
        );
        for (File dir : dirs) {
            if (!dir.exists()) continue;
            try {
                File canonicalDir = dir.getCanonicalFile();
                for (String name : candidatos) {
                    File target = new File(canonicalDir, name).getCanonicalFile();
                    if (target.getPath().startsWith(canonicalDir.getPath() + File.separator)
                            && target.exists() && target.isFile() && target.length() > 0) {
                        try (FileInputStream fis = new FileInputStream(target)) {
                            return fis.readAllBytes();
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private ResponseEntity<byte[]> servirAvatarPorDefecto() {
        try (InputStream in = getClass().getResourceAsStream("/static/img/default_avatar.png")) {
            if (in != null) {
                return ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_PNG)
                        .header(HttpHeaders.CACHE_CONTROL, "private, no-cache")
                        .body(in.readAllBytes());
            }
        } catch (Exception ignored) {}
        return ResponseEntity.notFound().build();
    }
}
