package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.PadreFamilia;
import com.cbtis134.sistema.repository.PadreFamiliaRepository;
import com.cbtis134.sistema.service.PadreFamiliaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/padres")
public class PadreAdminController {

    private static final DateTimeFormatter FECHA_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private PadreFamiliaRepository padreRepository;

    @Autowired
    private PadreFamiliaService padreService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    public PadreAdminController() {
    }

    public PadreAdminController(PadreFamiliaRepository padreRepository,
                                PadreFamiliaService padreService,
                                PasswordEncoder passwordEncoder) {
        this.padreRepository = padreRepository;
        this.padreService = padreService;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    public List<Map<String, Object>> listar(@RequestParam(required = false) String q) {
        List<PadreFamilia> todos = padreRepository.findAll();
        String qLower = (q != null && !q.isBlank()) ? q.trim().toLowerCase(Locale.ROOT) : null;
        Map<String, Optional<Alumno>> cacheAlumnos = new HashMap<>();
        List<Map<String, Object>> resultado = new ArrayList<>();

        for (PadreFamilia p : todos) {
            List<Map<String, Object>> hijosDetalle = new ArrayList<>();
            StringBuilder hijosNombres = new StringBuilder();
            for (String nc : p.getHijosNcontrol()) {
                if (nc == null || nc.isBlank()) continue;
                String keyNc = nc.trim().toUpperCase(Locale.ROOT);
                Optional<Alumno> alOpt = cacheAlumnos.computeIfAbsent(keyNc, padreService::buscarAlumnoPorNcontrol);
                Map<String, Object> detalle = construirDetalleHijo(nc, alOpt);
                hijosDetalle.add(detalle);
                hijosNombres.append(' ').append(safe(Objects.toString(detalle.get("nombreCompleto"), "")));
            }

            if (qLower != null) {
                String hijosNc = String.join(" ", p.getHijosNcontrol());
                String txt = (safe(p.getTelefono()) + " " + safe(p.getNombre()) + " " + hijosNc + hijosNombres)
                        .toLowerCase(Locale.ROOT);
                if (!txt.contains(qLower)) {
                    continue;
                }
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("telefono", p.getTelefono());
            item.put("nombre", p.getNombre());
            item.put("activo", p.isActivo());
            item.put("hijosNcontrol", p.getHijosNcontrol());
            item.put("hijosDetalle", hijosDetalle);
            item.put("fechaRegistro", p.getFechaRegistro());
            item.put("ultimoAcceso", p.getUltimoAcceso());
            resultado.add(item);
        }
        return resultado;
    }

    @PatchMapping("/{id}/estatus")
    public ResponseEntity<?> cambiarEstatus(@PathVariable String id, @RequestBody Map<String, Boolean> body) {
        return padreRepository.findById(id).map(p -> {
            boolean activo = body != null && Boolean.TRUE.equals(body.get("activo"));
            p.setActivo(activo);
            return ResponseEntity.ok((Object) padreRepository.save(p));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable String id, @RequestBody Map<String, String> body) {
        String nueva = body != null ? body.get("passwordNueva") : null;
        if (nueva == null || nueva.length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("error", "La contraseña temporal debe tener al menos 8 caracteres."));
        }
        return padreRepository.findById(id).map(p -> {
            p.setPassword(passwordEncoder.encode(nueva));
            padreRepository.save(p);
            return ResponseEntity.ok((Object) Map.of("ok", true, "mensaje", "Contraseña restablecida correctamente."));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/hijos")
    public ResponseEntity<?> listarHijos(@PathVariable String id) {
        Optional<PadreFamilia> opt = padreRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        PadreFamilia padre = opt.get();
        List<Map<String, Object>> hijos = new ArrayList<>();
        for (String nc : padre.getHijosNcontrol()) {
            if (nc == null || nc.isBlank()) continue;
            hijos.add(construirDetalleHijo(nc, padreService.buscarAlumnoPorNcontrol(nc)));
        }
        return ResponseEntity.ok(Map.of("padre", padre, "hijos", hijos));
    }

    private Map<String, Object> construirDetalleHijo(String nc, Optional<Alumno> alOpt) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("ncontrol", nc);
        if (alOpt != null && alOpt.isPresent()) {
            Alumno al = alOpt.get();
            item.put("encontrado", true);
            String nombreCompleto = String.join(" ",
                    Arrays.stream(new String[]{
                            al.getNombre(),
                            al.getPrimerApellido() != null ? al.getPrimerApellido() : al.getApepat(),
                            al.getSegundoApellido() != null ? al.getSegundoApellido() : al.getApemat()
                    })
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .toList());
            item.put("nombreCompleto", nombreCompleto);
            item.put("curp", safe(al.getCurp()));
            item.put("especialidad", safe(al.getEspecialidad()));
            item.put("grado", safe(al.getGrado()));
            item.put("grupo", safe(al.getGrupo()));
            item.put("turno", safe(al.getTurno()));
            item.put("estatus", safe(al.getEstatus()));
            item.put("nombretutor", safe(al.getNombretutor()));
            item.put("teltutor", safe(al.getTeltutor()));
            item.put("fotoUrl", safe(al.getFotoUrl()));
        } else {
            item.put("encontrado", false);
            item.put("nombreCompleto", "Alumno no localizado en catálogo");
        }
        return item;
    }

    @PostMapping("/{id}/vincular")
    public ResponseEntity<?> vincularManual(@PathVariable String id, @RequestBody Map<String, String> body) {
        String ncontrolRaw = body != null ? body.get("ncontrol") : null;
        if (ncontrolRaw == null || ncontrolRaw.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ingresa el número de control del alumno."));
        }
        Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(ncontrolRaw);
        if (alOpt.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No se encontró un alumno con ese número de control."));
        }
        Alumno al = alOpt.get();
        String ncontrolCanonico = padreService.obtenerNcontrolCanonico(al, ncontrolRaw);
        String telAnteriorAlumno = PadreFamiliaService.normalizarTelefono10(al.getTeltutor());

        return padreRepository.findById(id).map(p -> {
            if (p.getHijosNcontrol().stream().noneMatch(h -> h.equalsIgnoreCase(ncontrolCanonico))) {
                List<String> hijos = new ArrayList<>(p.getHijosNcontrol());
                hijos.add(ncontrolCanonico);
                p.setHijosNcontrol(hijos);
                padreRepository.save(p);
            }
            if (telAnteriorAlumno != null && !telAnteriorAlumno.equals(p.getTelefono())) {
                padreRepository.findByTelefono(telAnteriorAlumno).ifPresent(anterior -> {
                    if (!Objects.equals(anterior.getId(), p.getId())) {
                        List<String> filtrados = anterior.getHijosNcontrol().stream()
                                .filter(h -> h != null && !h.trim().equalsIgnoreCase(ncontrolCanonico))
                                .collect(Collectors.toList());
                        if (filtrados.size() != anterior.getHijosNcontrol().size()) {
                            anterior.setHijosNcontrol(filtrados);
                            padreRepository.save(anterior);
                        }
                    }
                });
            }
            padreService.sincronizarTutorEnAlumno(p, al);
            return ResponseEntity.ok((Object) p);
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/vincular/{ncontrol}")
    public ResponseEntity<?> desvincular(@PathVariable String id, @PathVariable String ncontrol) {
        String target = ncontrol.trim().toUpperCase(Locale.ROOT);
        return padreRepository.findById(id).map(p -> {
            p.setHijosNcontrol(p.getHijosNcontrol().stream()
                    .filter(h -> !h.trim().toUpperCase(Locale.ROOT).equals(target))
                    .collect(Collectors.toList()));
            return ResponseEntity.ok((Object) padreRepository.save(p));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> crear(@RequestBody Map<String, Object> body) {
        String tel = PadreFamiliaService.normalizarTelefono10(body != null ? Objects.toString(body.get("telefono"), null) : null);
        if (tel == null || tel.length() != 10) {
            return ResponseEntity.badRequest().body(Map.of("error", "El teléfono debe contener exactamente 10 dígitos."));
        }
        if (padreRepository.existsByTelefono(tel)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ya existe una cuenta registrada con ese teléfono."));
        }
        String password = body != null ? Objects.toString(body.get("password"), "") : "";
        if (password.length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("error", "La contraseña debe tener al menos 8 caracteres."));
        }

        String nombre = body != null ? safe(Objects.toString(body.get("nombre"), "")).trim().toUpperCase(Locale.ROOT) : "";
        String ncontrolRaw = body != null ? safe(Objects.toString(body.get("ncontrol"), "")).trim() : "";
        List<String> hijos = new ArrayList<>();

        if (!ncontrolRaw.isBlank()) {
            Optional<Alumno> alOpt = padreService.buscarAlumnoPorNcontrol(ncontrolRaw);
            if (alOpt.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "No se encontró un alumno con ese número de control."));
            }
            Alumno al = alOpt.get();
            hijos.add(padreService.obtenerNcontrolCanonico(al, ncontrolRaw));
            if (nombre.isBlank() && al.getNombretutor() != null && !al.getNombretutor().isBlank()) {
                nombre = al.getNombretutor().trim().toUpperCase(Locale.ROOT);
            }
        }

        if (nombre.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ingresa el nombre del padre o tutor."));
        }

        boolean activo = body == null || body.get("activo") == null || Boolean.TRUE.equals(body.get("activo"));

        PadreFamilia nuevo = new PadreFamilia();
        nuevo.setTelefono(tel);
        nuevo.setNombre(nombre);
        nuevo.setPassword(passwordEncoder.encode(password));
        nuevo.setActivo(activo);
        nuevo.setHijosNcontrol(hijos);
        nuevo.setFechaRegistro(LocalDateTime.now().format(FECHA_FMT));

        PadreFamilia guardado = padreRepository.save(nuevo);
        if (!guardado.getHijosNcontrol().isEmpty()) {
            padreService.sincronizarTutorHaciaAlumnos(guardado);
        }
        return ResponseEntity.ok(guardado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Optional<PadreFamilia> opt = padreRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        PadreFamilia p = opt.get();

        String tel = PadreFamiliaService.normalizarTelefono10(body != null ? Objects.toString(body.get("telefono"), null) : null);
        if (tel == null || tel.length() != 10) {
            return ResponseEntity.badRequest().body(Map.of("error", "El teléfono debe contener exactamente 10 dígitos."));
        }
        Optional<PadreFamilia> existente = padreRepository.findByTelefono(tel);
        if (existente.isPresent() && !id.equals(existente.get().getId())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Ese teléfono ya pertenece a otra cuenta registrada."));
        }

        String nombre = body != null ? safe(Objects.toString(body.get("nombre"), "")).trim().toUpperCase(Locale.ROOT) : "";
        if (nombre.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "El nombre del padre o tutor es obligatorio."));
        }

        String passwordNueva = body != null && body.get("passwordNueva") != null
                ? Objects.toString(body.get("passwordNueva"), "") : "";
        if (!passwordNueva.isBlank() && passwordNueva.length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("error", "La nueva contraseña debe tener al menos 8 caracteres."));
        }

        p.setTelefono(tel);
        p.setNombre(nombre);
        if (body != null && body.get("activo") != null) {
            p.setActivo(Boolean.TRUE.equals(body.get("activo")));
        }
        if (!passwordNueva.isBlank()) {
            p.setPassword(passwordEncoder.encode(passwordNueva));
        }

        PadreFamilia guardado = padreRepository.save(p);
        padreService.sincronizarTutorHaciaAlumnos(guardado);
        return ResponseEntity.ok(guardado);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminar(@PathVariable String id) {
        if (!padreRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        padreRepository.deleteById(id);
        return ResponseEntity.ok(Map.of("ok", true, "mensaje", "Cuenta eliminada correctamente."));
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
