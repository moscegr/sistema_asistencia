package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.config.ImageOptimizer;
import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.repository.AlumnoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/alumnos")
public class AlumnoController {

    @Autowired
    private AlumnoRepository alumnoRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired(required = false)
    private com.cbtis134.sistema.service.PadreFamiliaService padreFamiliaService;

    @GetMapping
    public ResponseEntity<List<Alumno>> obtenerTodos() {
        List<Alumno> lista = alumnoRepository.findAll();
        for (Alumno a : lista) {
            sanitizarFotoUrlParaUploads(a);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(HttpHeaders.EXPIRES, "0")
                .body(lista);
    }

    private void sanitizarFotoUrlParaUploads(Alumno a) {
        if (a == null) return;
        String mat = a.getNcontrol() != null && !a.getNcontrol().isBlank() ? a.getNcontrol().trim()
                : (a.getMatricula() != null && !a.getMatricula().isBlank() ? a.getMatricula().trim() : (a.getId() != null ? a.getId().trim() : null));

        if (mat != null && !mat.isEmpty()) {
            String respaldoB64 = a.obtenerRespaldoBase64();
            if (respaldoB64 != null) {
                if (a.getFotoBase64() == null || !ImageOptimizer.esBase64Imagen(a.getFotoBase64())) {
                    a.setFotoBase64(ImageOptimizer.optimizarFotoPerfil(respaldoB64));
                }
                String rutaBase = "/uploads/alumnos/" + mat + ".jpg";
                if (!ImageOptimizer.existeArchivoEnDisco(rutaBase)) {
                    ImageOptimizer.restaurarArchivoEnDisco("alumnos", mat + ".jpg", a.getFotoBase64());
                }
                if (a.getFotoUrl() == null || a.getFotoUrl().isBlank() || ImageOptimizer.esBase64Imagen(a.getFotoUrl())) {
                    a.setFotoUrl(rutaBase + "?v=" + (a.getFotoBase64().hashCode() & 0x7fffffff));
                } else if (!a.getFotoUrl().contains("?v=")) {
                    a.setFotoUrl(a.getFotoUrl() + "?v=" + (a.getFotoBase64().hashCode() & 0x7fffffff));
                }
            } else if (a.getFotoUrl() == null || a.getFotoUrl().isBlank() || ImageOptimizer.esBase64Imagen(a.getFotoUrl())) {
                a.setFotoUrl("/uploads/alumnos/" + mat + ".jpg?v=2");
            } else if (a.getFotoUrl().startsWith("/uploads/") && !a.getFotoUrl().contains("?v=")) {
                a.setFotoUrl(a.getFotoUrl() + "?v=2");
            }
            // Evitar inflar la respuesta JSON de listado con cadenas pesadas Base64
            a.setFotoBase64(null);
        }
    }

    @GetMapping("/diagnostico-fotos")
    public ResponseEntity<java.util.Map<String, Object>> diagnosticarYRestaurarFotos() {
        List<org.bson.Document> docs = mongoTemplate.findAll(org.bson.Document.class, "alumnos");
        int totalAlumnos = docs.size();
        int conBase64EnMongo = 0;
        int conArchivoEnDisco = 0;
        int restauradosADisco = 0;
        int respaldadosEnMongoDesdeDisco = 0;

        for (org.bson.Document doc : docs) {
            Object ncObj = doc.get("ncontrol") != null ? doc.get("ncontrol") : doc.get("matricula");
            String mat = ncObj != null ? String.valueOf(ncObj).trim() : (doc.get("_id") != null ? String.valueOf(doc.get("_id")).trim() : "");
            if (mat.isEmpty()) continue;

            String b64 = null;
            for (String campo : new String[]{"fotoBase64", "foto_base64", "fotoUrl", "foto_url", "foto", "imagen", "avatar"}) {
                Object val = doc.get(campo);
                if (val instanceof String s && ImageOptimizer.esBase64Imagen(s)) {
                    b64 = ImageOptimizer.normalizarDataUri(s);
                    break;
                }
            }

            String rutaDisco = "/uploads/alumnos/" + mat + ".jpg";
            boolean enDisco = ImageOptimizer.existeArchivoEnDisco(rutaDisco);

            if (b64 != null) {
                conBase64EnMongo++;
                if (!enDisco) {
                    if (ImageOptimizer.restaurarArchivoEnDisco("alumnos", mat + ".jpg", b64)) {
                        restauradosADisco++;
                        enDisco = true;
                    }
                }
                if (doc.get("fotoBase64") == null || !ImageOptimizer.esBase64Imagen(String.valueOf(doc.get("fotoBase64")))) {
                    doc.put("fotoBase64", ImageOptimizer.optimizarFotoPerfil(b64));
                    doc.put("fotoUrl", rutaDisco);
                    mongoTemplate.save(doc, "alumnos");
                }
            } else if (enDisco) {
                String recuperado = ImageOptimizer.leerArchivoDiscoComoBase64(rutaDisco);
                if (recuperado != null) {
                    doc.put("fotoBase64", recuperado);
                    doc.put("fotoUrl", rutaDisco);
                    mongoTemplate.save(doc, "alumnos");
                    respaldadosEnMongoDesdeDisco++;
                    conBase64EnMongo++;
                }
            }
            if (enDisco) {
                conArchivoEnDisco++;
            }
        }

        java.util.Map<String, Object> res = new java.util.LinkedHashMap<>();
        res.put("total_alumnos_bd", totalAlumnos);
        res.put("con_foto_base64_en_mongodb", conBase64EnMongo);
        res.put("con_archivo_fisico_en_disco", conArchivoEnDisco);
        res.put("restaurados_de_mongodb_a_disco", restauradosADisco);
        res.put("respaldados_de_disco_a_mongodb", respaldadosEnMongoDesdeDisco);
        res.put("upload_dir_activo", ImageOptimizer.getUploadDir());
        return ResponseEntity.ok(res);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Alumno> obtenerPorId(@PathVariable String id) {
        return alumnoRepository.findById(id)
                .map(a -> {
                    migrarFotoAlumnoSiBase64(a);
                    return ResponseEntity.ok(a);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/ncontrol/{ncontrol}")
    public ResponseEntity<Alumno> obtenerPorNControl(@PathVariable String ncontrol) {
        return alumnoRepository.findFirstByNcontrolOrMatricula(ncontrol, ncontrol)
                .map(a -> {
                    migrarFotoAlumnoSiBase64(a);
                    return ResponseEntity.ok(a);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/qr/{qrCode}")
    public ResponseEntity<Alumno> obtenerPorQr(@PathVariable String qrCode) {
        return alumnoRepository.findFirstByQrCode(qrCode)
                .map(a -> {
                    migrarFotoAlumnoSiBase64(a);
                    return ResponseEntity.ok(a);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private void migrarFotoAlumnoSiBase64(Alumno a) {
        if (a == null) return;
        String idArchivo = a.getNcontrol() != null && !a.getNcontrol().isBlank() ? a.getNcontrol().trim()
                : (a.getMatricula() != null && !a.getMatricula().isBlank() ? a.getMatricula().trim() : a.getId());

        String respaldoB64 = a.obtenerRespaldoBase64();
        if (ImageOptimizer.esBase64Imagen(a.getFotoUrl())) {
            String base64Opt = ImageOptimizer.optimizarFotoPerfil(a.getFotoUrl());
            a.setFotoBase64(base64Opt);
            String nuevaUrl = ImageOptimizer.guardarFotoPerfilEnDisco(base64Opt, "alumnos", idArchivo);
            a.setFotoUrl(nuevaUrl);
            try {
                alumnoRepository.save(a);
            } catch (Exception ignored) {}
        } else if (respaldoB64 != null && ImageOptimizer.esBase64Imagen(respaldoB64)) {
            if (a.getFotoBase64() == null) {
                a.setFotoBase64(ImageOptimizer.optimizarFotoPerfil(respaldoB64));
            }
            String rutaEsperada = "/uploads/alumnos/" + idArchivo + ".jpg";
            if (!ImageOptimizer.existeArchivoEnDisco(a.getFotoUrl()) && !ImageOptimizer.existeArchivoEnDisco(rutaEsperada)) {
                ImageOptimizer.restaurarArchivoEnDisco("alumnos", idArchivo + ".jpg", a.getFotoBase64());
            }
            if (a.getFotoUrl() == null || a.getFotoUrl().isBlank()) {
                a.setFotoUrl(rutaEsperada);
            }
        } else if (a.getFotoUrl() != null && a.getFotoUrl().startsWith("/uploads/")) {
            // Si existe el archivo en disco pero fotoBase64 estaba nulo en MongoDB, respaldarlo automáticamente
            if (ImageOptimizer.existeArchivoEnDisco(a.getFotoUrl())) {
                String recuperado = ImageOptimizer.leerArchivoDiscoComoBase64(a.getFotoUrl());
                if (recuperado != null) {
                    a.setFotoBase64(recuperado);
                    try {
                        alumnoRepository.save(a);
                    } catch (Exception ignored) {}
                }
            }
        }
    }

    private static String sanitizarTexto(String s) {
        if (s == null) return null;
        String sinAcentos = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.replaceAll("[^\\x20-\\x7E]", "").replaceAll("\\s+", " ").trim().toUpperCase();
    }

    private static String sanitizarAlfanumerico(String s) {
        if (s == null) return null;
        String sinAcentos = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.replaceAll("[^A-Za-z0-9]", "").trim().toUpperCase();
    }

    private static String sanitizarCorreo(String s) {
        if (s == null) return null;
        String sinAcentos = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.replaceAll("[^\\x20-\\x7E]", "").replaceAll("\\s+", "").toLowerCase();
    }

    private static String sanitizarTelefono(String s) {
        if (s == null) return null;
        return s.replaceAll("[^0-9]", "");
    }

    public static void sanitizarAlumno(Alumno a) {
        if (a == null) return;
        String mat = sanitizarAlfanumerico(a.getNcontrol() != null ? a.getNcontrol() : a.getMatricula());
        if (mat != null && !mat.isEmpty()) {
            a.setNcontrol(mat);
            a.setMatricula(mat);
        }
        if (a.getCurp() != null) a.setCurp(sanitizarAlfanumerico(a.getCurp()));
        if (a.getNombre() != null) a.setNombre(sanitizarTexto(a.getNombre()));
        if (a.getApepat() != null) a.setApepat(sanitizarTexto(a.getApepat()));
        if (a.getApemat() != null) a.setApemat(sanitizarTexto(a.getApemat()));
        if (a.getPrimerApellido() != null) a.setPrimerApellido(sanitizarTexto(a.getPrimerApellido()));
        if (a.getSegundoApellido() != null) a.setSegundoApellido(sanitizarTexto(a.getSegundoApellido()));
        if (a.getGenero() != null) a.setGenero(sanitizarTexto(a.getGenero()));
        if (a.getEmail() != null) a.setEmail(sanitizarCorreo(a.getEmail()));
        if (a.getCelular() != null) a.setCelular(sanitizarTelefono(a.getCelular()));
        if (a.getDireccion() != null) a.setDireccion(sanitizarTexto(a.getDireccion()));
        if (a.getEspecialidad() != null) a.setEspecialidad(sanitizarTexto(a.getEspecialidad()));
        if (a.getGrado() != null) a.setGrado(sanitizarAlfanumerico(a.getGrado()));
        if (a.getGrupo() != null) a.setGrupo(sanitizarAlfanumerico(a.getGrupo()));
        if (a.getNombretutor() != null) a.setNombretutor(sanitizarTexto(a.getNombretutor()));
        if (a.getTeltutor() != null) a.setTeltutor(sanitizarTelefono(a.getTeltutor()));
        if (a.getOcupaciontutor() != null) a.setOcupaciontutor(sanitizarTexto(a.getOcupaciontutor()));
        if (a.getAula_especifica() != null) a.setAula_especifica(sanitizarTexto(a.getAula_especifica()));
        if (a.getEscuela_procedencia() != null) a.setEscuela_procedencia(sanitizarTexto(a.getEscuela_procedencia()));
        if (a.getMotivo_baja() != null) a.setMotivo_baja(sanitizarTexto(a.getMotivo_baja()));

        if (a.getFotoUrl() != null && ImageOptimizer.esBase64Imagen(a.getFotoUrl())) {
            String idArchivo = mat != null && !mat.isEmpty() ? mat
                    : (a.getCurp() != null && !a.getCurp().isEmpty() ? a.getCurp() : a.getId());
            String base64Opt = ImageOptimizer.optimizarFotoPerfil(a.getFotoUrl());
            a.setFotoBase64(base64Opt);
            a.setFotoUrl(ImageOptimizer.guardarFotoPerfilEnDisco(base64Opt, "alumnos", idArchivo));
        }

        String nomCompleto = ((a.getNombre() != null ? a.getNombre() : "") + " " +
                (a.getApepat() != null ? a.getApepat() : "") + " " +
                (a.getApemat() != null ? a.getApemat() : "")).replaceAll("\\s+", " ").trim();
        String qrLimpiado = ((mat != null ? mat : "") + "|" + nomCompleto).trim();
        if (qrLimpiado.length() > 48) qrLimpiado = qrLimpiado.substring(0, 48).trim();
        a.setQrCode(qrLimpiado);
        a.setQr_texto(qrLimpiado);
    }

    /**
     * Preserva el respaldo fotoBase64, descriptor facial y padecimientos almacenados en MongoDB
     * cuando se actualiza un alumno existente desde Punto de Control (escaneo.js), Monitoreo de Salud
     * o Edición de Alumno sin haber reemplazado ni eliminado la fotografía.
     */
    private void preservarMultimediaExistente(Alumno nuevo, Alumno existente) {
        if (nuevo == null || existente == null) return;
        nuevo.setId(existente.getId());

        String fotoIncoming = nuevo.getFotoUrl();
        boolean esNuevaBase64 = fotoIncoming != null && ImageOptimizer.esBase64Imagen(fotoIncoming);
        boolean eliminarExplicito = "__DELETE__".equals(fotoIncoming);

        if (eliminarExplicito) {
            ImageOptimizer.eliminarArchivoDisco(existente.getFotoUrl());
            nuevo.setFotoUrl(null);
            nuevo.setFotoBase64(null);
            nuevo.setDescriptor_facial(null);
            return;
        }

        if (!esNuevaBase64) {
            // Si la petición trae una URL /uploads/... (o nula sin intención de borrar) pero no trae fotoBase64
            if (nuevo.getFotoBase64() == null || !ImageOptimizer.esBase64Imagen(nuevo.getFotoBase64())) {
                String respaldoExistente = existente.obtenerRespaldoBase64();
                if (respaldoExistente != null && ImageOptimizer.esBase64Imagen(respaldoExistente)) {
                    nuevo.setFotoBase64(ImageOptimizer.optimizarFotoPerfil(respaldoExistente));
                } else {
                    String urlDisco = (fotoIncoming != null && fotoIncoming.startsWith("/uploads/")) ? fotoIncoming : existente.getFotoUrl();
                    String b64Disco = ImageOptimizer.leerArchivoDiscoComoBase64(urlDisco);
                    if (b64Disco != null) {
                        nuevo.setFotoBase64(b64Disco);
                    }
                }
            }
            if ((fotoIncoming == null || fotoIncoming.isBlank()) && existente.getFotoUrl() != null && nuevo.getFotoBase64() != null) {
                nuevo.setFotoUrl(existente.getFotoUrl());
            }
        }

        if ((nuevo.getDescriptor_facial() == null || nuevo.getDescriptor_facial().isEmpty())
                && existente.getDescriptor_facial() != null && !existente.getDescriptor_facial().isEmpty()) {
            nuevo.setDescriptor_facial(existente.getDescriptor_facial());
        }

        if (nuevo.getPadecimientos_registrados() == null && existente.getPadecimientos_registrados() != null) {
            nuevo.setPadecimientos_registrados(existente.getPadecimientos_registrados());
        }
    }

    /**
     * Cuando se corrige/cambia el número de control de un alumno existente,
     * migra su archivo de fotografía en disco y actualiza las referencias históricas
     * en todas las colecciones relacionadas para no dejar datos huérfanos.
     */
    private void migrarReferenciasMatricula(String matriculaAnterior, String matriculaNueva, Alumno alumnoActualizado) {
        if (matriculaAnterior == null || matriculaAnterior.isBlank()
                || matriculaNueva == null || matriculaNueva.isBlank()
                || matriculaAnterior.equalsIgnoreCase(matriculaNueva)) {
            return;
        }

        // 1. Migrar fotografía del alumno al nuevo nombre de archivo (/uploads/alumnos/{matriculaNueva}.jpg)
        String rutaVieja = "/uploads/alumnos/" + matriculaAnterior + ".jpg";
        String rutaNueva = "/uploads/alumnos/" + matriculaNueva + ".jpg";
        String b64 = alumnoActualizado.getFotoBase64();
        if ((b64 == null || !ImageOptimizer.esBase64Imagen(b64)) && ImageOptimizer.existeArchivoEnDisco(rutaVieja)) {
            b64 = ImageOptimizer.leerArchivoDiscoComoBase64(rutaVieja);
            if (b64 != null) {
                alumnoActualizado.setFotoBase64(b64);
            }
        }
        if (b64 != null && ImageOptimizer.esBase64Imagen(b64)) {
            ImageOptimizer.restaurarArchivoEnDisco("alumnos", matriculaNueva + ".jpg", b64);
            alumnoActualizado.setFotoUrl(rutaNueva);
            ImageOptimizer.eliminarArchivoDisco(rutaVieja);
        } else if (alumnoActualizado.getFotoUrl() != null && alumnoActualizado.getFotoUrl().contains(matriculaAnterior)) {
            alumnoActualizado.setFotoUrl(rutaNueva);
        }

        // 2. Actualizar colecciones relacionadas en MongoDB en cascada
        if (mongoTemplate == null) return;
        try {
            mongoTemplate.updateMulti(
                    new Query(Criteria.where("matricula").is(matriculaAnterior)),
                    new Update().set("matricula", matriculaNueva),
                    "registros_diarios");

            mongoTemplate.updateMulti(
                    new Query(Criteria.where("matricula").is(matriculaAnterior)),
                    new Update().set("matricula", matriculaNueva),
                    "pases_salida");

            mongoTemplate.updateMulti(
                    new Query(Criteria.where("matricula").is(matriculaAnterior)),
                    new Update().set("matricula", matriculaNueva),
                    "justificantes");
            mongoTemplate.updateMulti(
                    new Query(Criteria.where("ncontrol").is(matriculaAnterior)),
                    new Update().set("ncontrol", matriculaNueva),
                    "justificantes");

            mongoTemplate.updateMulti(
                    new Query(Criteria.where("matricula").is(matriculaAnterior)),
                    new Update().set("matricula", matriculaNueva),
                    "incidencias");
            mongoTemplate.updateMulti(
                    new Query(Criteria.where("ncontrol").is(matriculaAnterior)),
                    new Update().set("ncontrol", matriculaNueva),
                    "incidencias");

            mongoTemplate.updateMulti(
                    new Query(Criteria.where("noControl").is(matriculaAnterior)),
                    new Update().set("noControl", matriculaNueva),
                    "boletas_siseems");

            // Actualizar vínculos en cuentas de Padres de Familia (padres.hijosNcontrol)
            List<org.bson.Document> padres = mongoTemplate.find(
                    new Query(Criteria.where("hijosNcontrol").is(matriculaAnterior)),
                    org.bson.Document.class,
                    "padres");
            for (org.bson.Document p : padres) {
                Object rawHijos = p.get("hijosNcontrol");
                if (rawHijos instanceof List<?> lista) {
                    java.util.LinkedHashSet<String> nuevosHijos = new java.util.LinkedHashSet<>();
                    for (Object item : lista) {
                        if (item == null) continue;
                        String val = String.valueOf(item).trim();
                        if (val.equalsIgnoreCase(matriculaAnterior)) {
                            nuevosHijos.add(matriculaNueva);
                        } else if (!val.isEmpty()) {
                            nuevosHijos.add(val);
                        }
                    }
                    p.put("hijosNcontrol", new java.util.ArrayList<>(nuevosHijos));
                    mongoTemplate.save(p, "padres");
                }
            }
        } catch (Exception e) {
            System.err.println("[ALUMNOS] Aviso al migrar referencias de matrícula " + matriculaAnterior + " -> " + matriculaNueva + ": " + e.getMessage());
        }
    }

    @PostMapping
    public ResponseEntity<?> guardar(@RequestBody Alumno alumno) {
        Alumno existente = null;
        if (alumno.getId() != null && !alumno.getId().isBlank()) {
            existente = alumnoRepository.findById(alumno.getId()).orElse(null);
        }
        if (existente == null) {
            String searchKey = alumno.getNcontrol() != null ? alumno.getNcontrol() : alumno.getMatricula();
            if (searchKey != null && !searchKey.isBlank()) {
                String cleanKey = sanitizarAlfanumerico(searchKey);
                existente = alumnoRepository.findFirstByNcontrolOrMatricula(cleanKey, cleanKey).orElse(null);
            }
        }

        String matriculaAnterior = existente != null
                ? sanitizarAlfanumerico(existente.getNcontrol() != null ? existente.getNcontrol() : existente.getMatricula())
                : null;
        String matriculaNueva = sanitizarAlfanumerico(alumno.getNcontrol() != null ? alumno.getNcontrol() : alumno.getMatricula());

        // Validar que el nuevo número de control no pertenezca ya a otro alumno distinto
        if (existente != null && matriculaNueva != null && !matriculaNueva.isBlank()
                && !matriculaNueva.equalsIgnoreCase(matriculaAnterior)) {
            java.util.Optional<Alumno> conflicto = alumnoRepository.findFirstByNcontrolOrMatricula(matriculaNueva, matriculaNueva);
            if (conflicto.isPresent() && !java.util.Objects.equals(conflicto.get().getId(), existente.getId())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of(
                        "error", "El número de control " + matriculaNueva + " ya está registrado en otro estudiante."
                ));
            }
        }

        String telAnterior = existente != null ? existente.getTeltutor() : null;
        if (existente != null) {
            preservarMultimediaExistente(alumno, existente);
        }
        sanitizarAlumno(alumno);
        if (existente != null && matriculaAnterior != null && !matriculaAnterior.isBlank()
                && matriculaNueva != null && !matriculaNueva.isBlank()
                && !matriculaAnterior.equalsIgnoreCase(matriculaNueva)) {
            migrarReferenciasMatricula(matriculaAnterior, matriculaNueva, alumno);
        }
        Alumno guardado = alumnoRepository.save(alumno);
        if (padreFamiliaService != null) {
            padreFamiliaService.sincronizarAlumnoHaciaTutor(guardado, telAnterior);
        }
        return ResponseEntity.ok(guardado);
    }

    @PatchMapping("/{matricula}/estado")
    public ResponseEntity<?> actualizarEstadoAsistencia(@PathVariable String matricula, @RequestBody java.util.Map<String, String> body) {
        String cleanKey = sanitizarAlfanumerico(matricula);
        return alumnoRepository.findFirstByNcontrolOrMatricula(cleanKey, cleanKey)
                .map(alumno -> {
                    String nuevoEstado = body != null ? body.get("estado") : null;
                    if (nuevoEstado != null && !nuevoEstado.isBlank()) {
                        alumno.setEstado(sanitizarTexto(nuevoEstado));
                    }
                    String fechaUltima = body != null ? body.get("fecha_ultima_asistencia") : null;
                    if (fechaUltima != null && !fechaUltima.isBlank()) {
                        alumno.setFecha_ultima_asistencia(fechaUltima.trim());
                    }
                    alumnoRepository.save(alumno);
                    return ResponseEntity.ok(java.util.Map.of("status", "ok", "matricula", cleanKey, "estado", alumno.getEstado()));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/foto")
    public ResponseEntity<?> eliminarFotoAlumno(@PathVariable String id) {
        String cleanKey = id != null ? id.trim() : "";
        return alumnoRepository.findById(cleanKey)
                .or(() -> alumnoRepository.findFirstByNcontrolOrMatricula(cleanKey, cleanKey))
                .map(alumno -> {
                    ImageOptimizer.eliminarArchivoDisco(alumno.getFotoUrl());
                    alumno.setFotoUrl(null);
                    alumno.setFotoBase64(null);
                    alumno.setDescriptor_facial(null);
                    alumnoRepository.save(alumno);
                    return ResponseEntity.ok(java.util.Map.of(
                            "status", "ok",
                            "mensaje", "Fotografía del alumno eliminada correctamente."
                    ));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/bulk")
    public ResponseEntity<List<Alumno>> guardarMasivo(@RequestBody List<Alumno> alumnos) {
        if (alumnos == null || alumnos.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        List<Alumno> nuevosParaGuardar = new java.util.ArrayList<>();
        java.util.Set<String> matriculasEnLote = new java.util.HashSet<>();
        for (Alumno a : alumnos) {
            sanitizarAlumno(a);
            String searchKey = a.getNcontrol() != null ? a.getNcontrol() : a.getMatricula();
            if (searchKey == null || searchKey.isBlank()) {
                continue;
            }
            if (!matriculasEnLote.add(searchKey)) {
                continue;
            }
            // Si ya existe en base de datos, NO actualizar ni modificar el registro existente
            if (alumnoRepository.findFirstByNcontrolOrMatricula(searchKey, searchKey).isPresent()) {
                continue;
            }
            nuevosParaGuardar.add(a);
        }
        List<Alumno> guardados = nuevosParaGuardar.isEmpty() ? List.of() : alumnoRepository.saveAll(nuevosParaGuardar);
        return ResponseEntity.ok(guardados);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable String id, @RequestBody Alumno alumnoActualizado) {
        return alumnoRepository.findById(id)
                .map(existente -> {
                    String matriculaAnterior = sanitizarAlfanumerico(existente.getNcontrol() != null ? existente.getNcontrol() : existente.getMatricula());
                    String matriculaNueva = sanitizarAlfanumerico(alumnoActualizado.getNcontrol() != null ? alumnoActualizado.getNcontrol() : alumnoActualizado.getMatricula());

                    if (matriculaNueva != null && !matriculaNueva.isBlank() && !matriculaNueva.equalsIgnoreCase(matriculaAnterior)) {
                        java.util.Optional<Alumno> conflicto = alumnoRepository.findFirstByNcontrolOrMatricula(matriculaNueva, matriculaNueva);
                        if (conflicto.isPresent() && !java.util.Objects.equals(conflicto.get().getId(), existente.getId())) {
                            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of(
                                    "error", "El número de control " + matriculaNueva + " ya está registrado en otro estudiante."
                            ));
                        }
                    }

                    String telAnterior = existente.getTeltutor();
                    preservarMultimediaExistente(alumnoActualizado, existente);
                    sanitizarAlumno(alumnoActualizado);
                    alumnoActualizado.setId(id);
                    if (matriculaAnterior != null && !matriculaAnterior.isBlank()
                            && matriculaNueva != null && !matriculaNueva.isBlank()
                            && !matriculaAnterior.equalsIgnoreCase(matriculaNueva)) {
                        migrarReferenciasMatricula(matriculaAnterior, matriculaNueva, alumnoActualizado);
                    }
                    Alumno guardado = alumnoRepository.save(alumnoActualizado);
                    if (padreFamiliaService != null) {
                        padreFamiliaService.sincronizarAlumnoHaciaTutor(guardado, telAnterior);
                    }
                    return ResponseEntity.ok(guardado);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/depurar-inactivos")
    public ResponseEntity<java.util.Map<String, Object>> depurarAlumnosInactivos() {
        List<Alumno> todos = alumnoRepository.findAll();
        List<Alumno> aEliminar = todos.stream()
                .filter(a -> {
                    String est = a.getEstatus_escolar() != null ? a.getEstatus_escolar() : (a.getEstatus() != null ? a.getEstatus() : "Activo");
                    return "BAJA".equalsIgnoreCase(est) || "EGRESADO".equalsIgnoreCase(est) || "INACTIVO".equalsIgnoreCase(est);
                })
                .toList();

        // Recopilar todas las matrículas/ncontrol a borrar en cascada
        List<String> matriculas = aEliminar.stream()
                .flatMap(a -> java.util.stream.Stream.of(a.getMatricula(), a.getNcontrol()))
                .filter(m -> m != null && !m.isBlank())
                .distinct()
                .toList();

        if (!matriculas.isEmpty()) {
            Criteria critMatricula = Criteria.where("matricula").in(matriculas);
            Criteria critNcontrol  = Criteria.where("ncontrol").in(matriculas);

            mongoTemplate.remove(new Query(critMatricula), "registros_diarios");
            mongoTemplate.remove(new Query(critMatricula), "incidencias");
            mongoTemplate.remove(new Query(critNcontrol),  "incidencias");
            mongoTemplate.remove(new Query(critMatricula), "justificantes");
            mongoTemplate.remove(new Query(critNcontrol),  "justificantes");
            mongoTemplate.remove(
                    new Query(new Criteria().andOperator(
                            critMatricula, Criteria.where("es_grupal").ne(true))),
                    "pases_salida");
        }

        for (Alumno a : aEliminar) {
            ImageOptimizer.eliminarArchivoDisco(a.getFotoUrl());
        }
        alumnoRepository.deleteAll(aEliminar);
        return ResponseEntity.ok(java.util.Map.of(
                "eliminados", aEliminar.size(),
                "mensaje", "Se eliminaron permanentemente " + aEliminar.size() + " alumnos con estatus Baja, Egresado o Inactivo."
        ));
    }

    @PatchMapping("/{matricula}/descriptor-facial")
    public ResponseEntity<?> actualizarDescriptorFacial(@PathVariable String matricula, @RequestBody List<Double> descriptor) {
        return alumnoRepository.findFirstByNcontrolOrMatricula(matricula, matricula)
                .map(alumno -> {
                    alumno.setDescriptor_facial(descriptor);
                    alumnoRepository.save(alumno);
                    return ResponseEntity.ok(java.util.Map.of("status", "ok", "matricula", matricula));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        return alumnoRepository.findById(id)
                .or(() -> alumnoRepository.findFirstByNcontrolOrMatricula(id, id))
                .map(alumno -> {
                    String matricula = alumno.getMatricula() != null ? alumno.getMatricula()
                            : alumno.getNcontrol() != null ? alumno.getNcontrol() : id;
                    String ncontrol = alumno.getNcontrol() != null ? alumno.getNcontrol() : matricula;

                    // ── Borrado en cascada ──────────────────────────────────────────────
                    // Registros diarios
                    mongoTemplate.remove(
                            new Query(Criteria.where("matricula").in(matricula, ncontrol)),
                            "registros_diarios");

                    // Incidencias de alumno
                    mongoTemplate.remove(
                            new Query(Criteria.where("matricula").in(matricula, ncontrol)),
                            "incidencias");
                    mongoTemplate.remove(
                            new Query(Criteria.where("ncontrol").in(matricula, ncontrol)),
                            "incidencias");

                    // Justificantes
                    mongoTemplate.remove(
                            new Query(Criteria.where("matricula").in(matricula, ncontrol)),
                            "justificantes");
                    mongoTemplate.remove(
                            new Query(Criteria.where("ncontrol").in(matricula, ncontrol)),
                            "justificantes");

                    // Pases de salida individuales (grupales NO se tocan, son del grupo)
                    mongoTemplate.remove(
                            new Query(new Criteria().andOperator(
                                    Criteria.where("matricula").in(matricula, ncontrol),
                                    Criteria.where("es_grupal").ne(true))),
                            "pases_salida");

                    // ── Borrar archivo de foto y registro del alumno ────────────────────
                    ImageOptimizer.eliminarArchivoDisco(alumno.getFotoUrl());
                    alumnoRepository.delete(alumno);
                    return ResponseEntity.ok().<Void>build();
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
