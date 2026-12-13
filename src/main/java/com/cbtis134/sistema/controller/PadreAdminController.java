package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.PadreFamilia;
import com.cbtis134.sistema.repository.PadreFamiliaRepository;
import com.cbtis134.sistema.service.PadreFamiliaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/padres")
public class PadreAdminController {

    @Autowired
    private PadreFamiliaRepository padreRepository;

    @Autowired
    private PadreFamiliaService padreService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @GetMapping
    public List<PadreFamilia> listar(@RequestParam(required = false) String q) {
        List<PadreFamilia> todos = padreRepository.findAll();
        if (q == null || q.isBlank()) {
            return todos;
        }
        String qLower = q.trim().toLowerCase(Locale.ROOT);
        return todos.stream().filter(p -> {
            String hijos = String.join(" ", p.getHijosNcontrol());
            String txt = (safe(p.getTelefono()) + " " + safe(p.getNombre()) + " " + hijos).toLowerCase(Locale.ROOT);
            return txt.contains(qLower);
        }).collect(Collectors.toList());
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
        String ncontrolCanonico = padreService.obtenerNcontrolCanonico(alOpt.get(), ncontrolRaw);
        return padreRepository.findById(id).map(p -> {
            if (p.getHijosNcontrol().stream().noneMatch(h -> h.equalsIgnoreCase(ncontrolCanonico))) {
                p.getHijosNcontrol().add(ncontrolCanonico);
                padreRepository.save(p);
            }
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

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
