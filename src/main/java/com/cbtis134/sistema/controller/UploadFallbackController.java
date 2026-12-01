package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.config.ImageOptimizer;
import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.Usuario;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Controlador de contingencia para /uploads/**.
 * Si un archivo físico solicitado no existe en /app/uploads (por ejemplo, tras un despliegue
 * o reinicio del contenedor Docker), intenta reconstruirlo instantáneamente a partir del
 * respaldo Base64 almacenado en MongoDB.
 * Si no cuenta con fotografía, devuelve transparentemente el avatar por defecto con HTTP 200,
 * garantizando que las credenciales, gafetes, tablas y vistas jamás muestren errores 404 ni recuadros vacíos.
 */
@Controller
@RequestMapping("/uploads")
public class UploadFallbackController {

    @Autowired(required = false)
    private UsuarioRepository usuarioRepository;

    @Autowired(required = false)
    private AlumnoRepository alumnoRepository;

    @Autowired(required = false)
    private org.springframework.data.mongodb.core.MongoTemplate mongoTemplate;

    @GetMapping("/{categoria}/{nombreArchivo:.+}")
    public ResponseEntity<byte[]> servirOReconstruirArchivo(
            @PathVariable("categoria") String categoria,
            @PathVariable("nombreArchivo") String nombreArchivo,
            Authentication auth) {

        String safeCat = categoria != null ? categoria.trim().toLowerCase() : "general";
        String cleanNombre = nombreArchivo != null ? nombreArchivo.trim() : "";
        int qIdx = cleanNombre.indexOf('?');
        if (qIdx >= 0) {
            cleanNombre = cleanNombre.substring(0, qIdx);
        }

        // Validación estricta contra Path Traversal y nombres malformados
        if (safeCat.isEmpty() || cleanNombre.isEmpty()
                || safeCat.contains("..") || safeCat.contains("/") || safeCat.contains("\\") || safeCat.contains("\0")
                || cleanNombre.contains("..") || cleanNombre.contains("/") || cleanNombre.contains("\\") || cleanNombre.contains("\0")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .build();
        }

        boolean autenticado = ConfiguracionController.esUsuarioAutenticado(auth);
        boolean esAdmin = ConfiguracionController.esAdministrador(auth);
        String lowerName = cleanNombre.toLowerCase();

        // Control de acceso en profundidad (Defense-in-Depth) por categoría y archivo
        if ("logos".equals(safeCat)) {
            boolean esFirma = lowerName.contains("firma");
            boolean esSello = lowerName.contains("sello");
            boolean esLogoPublico = !esFirma && !esSello && (
                    lowerName.startsWith("logo_plantel")
                    || lowerName.startsWith("logo_inicio")
                    || lowerName.startsWith("tigre")
            );

            if (!esLogoPublico) {
                if (!autenticado) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .header(HttpHeaders.CACHE_CONTROL, "no-store")
                            .build();
                }
                if (!esAdmin) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .header(HttpHeaders.CACHE_CONTROL, "no-store")
                            .build();
                }
            }

            // 1. Para logotipos institucionales, MongoDB es siempre la fuente primaria de la verdad
            try {
                org.bson.Document doc = obtenerDocumentoSistema();
                if (doc != null) {
                        boolean esInicio = lowerName.contains("inicio") || lowerName.contains("tigre");
                        String campoB64 = esFirma ? "firma_director_base64" : (esSello ? "sello_institucional_base64" : (esInicio ? "logo_inicio_base64" : "logo_plantel_base64"));
                        String campoUrl = esFirma ? "firma_director_url" : (esSello ? "sello_institucional_url" : (esInicio ? "logo_inicio_url" : "logo_plantel_url"));

                        // Para firma y sello: exigir coincidencia exacta con el archivo configurado en MongoDB
                        // (evita enumeración/adivinación de nombres genéricos como /uploads/logos/sello.png)
                        if (esFirma || esSello) {
                            String configuredFilename = extraerNombreArchivoDeUrl(doc.getString(campoUrl));
                            if (configuredFilename == null || !configuredFilename.equalsIgnoreCase(cleanNombre)) {
                                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                                        .build();
                            }
                        }

                        String base64 = doc.getString(campoB64);
                        if (base64 == null || !ImageOptimizer.esBase64Imagen(base64)) {
                            String urlVal = doc.getString(campoUrl);
                            if (urlVal != null && ImageOptimizer.esBase64Imagen(urlVal)) {
                                base64 = urlVal;
                            }
                        }

                        if (base64 != null && ImageOptimizer.esBase64Imagen(base64)) {
                            ImageOptimizer.restaurarArchivoEnDisco("logos", cleanNombre, base64);
                            byte[] bytesImg = ImageOptimizer.decodificarBase64Seguro(base64);
                            if (bytesImg != null && bytesImg.length > 0) {
                                MediaType mt = (base64.startsWith("data:image/png") || lowerName.endsWith(".png"))
                                        ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
                                if (esFirma || esSello) {
                                    return ResponseEntity.ok()
                                            .contentType(mt)
                                            .header(HttpHeaders.CACHE_CONTROL, "private, no-store, no-cache, must-revalidate")
                                            .header(HttpHeaders.PRAGMA, "no-cache")
                                            .header(HttpHeaders.EXPIRES, "0")
                                            .body(bytesImg);
                                }
                                return ResponseEntity.ok()
                                        .contentType(mt)
                                        .header(HttpHeaders.CACHE_CONTROL, "public, max-age=60, must-revalidate")
                                        .body(bytesImg);
                            }
                        }
                    }
                } catch (Exception ignored) {}

            // Si es firma o sello y no se resolvió por coincidencia exacta, no hacer fallback por comodín en disco
            if (esFirma || esSello) {
                File exactTarget = buscarArchivoExactoEnDisco("logos", cleanNombre);
                if (exactTarget != null && exactTarget.exists() && exactTarget.isFile() && exactTarget.length() > 0) {
                    try (FileInputStream fis = new FileInputStream(exactTarget)) {
                        byte[] data = fis.readAllBytes();
                        MediaType mt = inferirMediaType(exactTarget.getName());
                        return ResponseEntity.ok()
                                .contentType(mt)
                                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, no-cache, must-revalidate")
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .header(HttpHeaders.EXPIRES, "0")
                                .body(data);
                    } catch (Exception ignored) {}
                }
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
        } else if ("alumnos".equals(safeCat) || "usuarios".equals(safeCat)) {
            if (!autenticado) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
        } else {
            if (!autenticado) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
            if (!esAdmin) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
        }

        // 2. Verificar si el archivo ya existe físicamente en disco (en /app/uploads, getUploadDir o user.dir)
        File target = buscarArchivoEnDisco(safeCat, cleanNombre);
        if (target != null && target.exists() && target.isFile() && target.length() > 0) {
            try (FileInputStream fis = new FileInputStream(target)) {
                byte[] data = fis.readAllBytes();
                MediaType mt = inferirMediaType(target.getName());
                String cacheHeader = "logos".equals(safeCat)
                        ? "public, max-age=60, must-revalidate"
                        : "private, no-cache, must-revalidate";
                return ResponseEntity.ok()
                        .contentType(mt)
                        .header(HttpHeaders.CACHE_CONTROL, cacheHeader)
                        .body(data);
            } catch (Exception ignored) {}
        }

        // 3. Si no existe en disco, reconstruir o servir fallback según categoría
        String idKey = cleanNombre.replaceAll("\\.[^.]+$", "").trim();

        if ("usuarios".equals(safeCat)) {
            String base64 = buscarBase64UsuarioEnMongo(idKey);
            if (base64 != null && ImageOptimizer.esBase64Imagen(base64)) {
                String normB64 = ImageOptimizer.normalizarDataUri(base64);
                ImageOptimizer.restaurarArchivoEnDisco("usuarios", cleanNombre, normB64);
                byte[] bytesImg = ImageOptimizer.decodificarBase64Seguro(normB64);
                if (bytesImg != null && bytesImg.length > 0) {
                    MediaType mt = normB64.startsWith("data:image/png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
                    return ResponseEntity.ok()
                            .contentType(mt)
                            .header(HttpHeaders.CACHE_CONTROL, "private, no-cache, must-revalidate")
                            .body(bytesImg);
                }
            }
            return servirDefaultAvatar();
        }

        if ("alumnos".equals(safeCat)) {
            String base64 = buscarBase64AlumnoEnMongo(idKey);
            if (base64 != null && ImageOptimizer.esBase64Imagen(base64)) {
                String normB64 = ImageOptimizer.normalizarDataUri(base64);
                ImageOptimizer.restaurarArchivoEnDisco("alumnos", cleanNombre, normB64);
                byte[] bytesImg = ImageOptimizer.decodificarBase64Seguro(normB64);
                if (bytesImg != null && bytesImg.length > 0) {
                    MediaType mt = normB64.startsWith("data:image/png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
                    return ResponseEntity.ok()
                            .contentType(mt)
                            .header(HttpHeaders.CACHE_CONTROL, "private, no-cache, must-revalidate")
                            .body(bytesImg);
                }
            }
            return servirDefaultAvatar();
        }

        if ("logos".equals(safeCat)) {
            if (lowerName.contains("inicio") || lowerName.contains("tigre")) {
                return servirRecursoClasspath("/static/img/tigres.png", MediaType.IMAGE_PNG);
            } else {
                return servirRecursoClasspath("/static/img/logo_aniversario.jpg", MediaType.IMAGE_JPEG);
            }
        }

        return servirDefaultAvatar();
    }

    protected org.bson.Document obtenerDocumentoSistema() {
        if (mongoTemplate == null) return null;
        return mongoTemplate.findById("sistema", org.bson.Document.class, "configuracion");
    }

    private String extraerNombreArchivoDeUrl(String url) {
        if (url == null || url.isBlank()) return null;
        String clean = url.trim();
        int qIdx = clean.indexOf('?');
        if (qIdx >= 0) clean = clean.substring(0, qIdx);
        int lastSlash = clean.lastIndexOf('/');
        String file = lastSlash >= 0 ? clean.substring(lastSlash + 1) : clean;
        return file.isBlank() ? null : file;
    }

    private File buscarArchivoExactoEnDisco(String safeCat, String cleanNombre) {
        List<File> baseDirs = new ArrayList<>();
        baseDirs.add(new File(ImageOptimizer.getUploadDir()));
        baseDirs.add(new File("/app/uploads"));
        baseDirs.add(new File(System.getProperty("user.dir"), "uploads"));
        baseDirs.add(new File(System.getProperty("java.io.tmpdir"), "cbtis_uploads"));

        for (File base : baseDirs) {
            if (base == null || !base.exists()) continue;
            try {
                File folder = new File(base, safeCat).getCanonicalFile();
                if (!folder.exists()) continue;
                File target = new File(folder, cleanNombre).getCanonicalFile();
                if (!target.getPath().startsWith(folder.getPath() + File.separator)) continue;
                if (target.exists() && target.isFile() && target.length() > 0) {
                    return target;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private ResponseEntity<byte[]> servirDefaultAvatar() {
        try (InputStream in = getClass().getResourceAsStream("/static/img/default_avatar.png")) {
            if (in != null) {
                byte[] data = in.readAllBytes();
                return ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_PNG)
                        .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate")
                        .header(HttpHeaders.PRAGMA, "no-cache")
                        .header(HttpHeaders.EXPIRES, "0")
                        .body(data);
            }
        } catch (Exception ignored) {}
        return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }

    private ResponseEntity<byte[]> servirRecursoClasspath(String classpathLocation, MediaType mediaType) {
        try (InputStream in = getClass().getResourceAsStream(classpathLocation)) {
            if (in != null) {
                byte[] data = in.readAllBytes();
                return ResponseEntity.ok()
                        .contentType(mediaType)
                        .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
                        .body(data);
            }
        } catch (Exception ignored) {}
        return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }

    /**
     * Busca exhaustivamente la fotografía en Base64 de un administrativo/docente en MongoDB,
     * soportando búsqueda por RFC, UID, ID o correo y cualquier campo de imagen.
     */
    private String buscarBase64UsuarioEnMongo(String idKey) {
        if (idKey == null || idKey.isBlank()) return null;

        if (mongoTemplate != null) {
            try {
                String upper = idKey.trim().toUpperCase();
                List<org.springframework.data.mongodb.core.query.Criteria> crits = new ArrayList<>();
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("rfc").is(upper));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("rfc").is(idKey.trim()));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("_id").is(idKey.trim()));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("uid").is(idKey.trim()));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("correo").is(idKey.trim().toLowerCase()));

                org.springframework.data.mongodb.core.query.Query q = new org.springframework.data.mongodb.core.query.Query(
                        new org.springframework.data.mongodb.core.query.Criteria().orOperator(crits.toArray(new org.springframework.data.mongodb.core.query.Criteria[0]))
                );
                List<org.bson.Document> docs = mongoTemplate.find(q, org.bson.Document.class, "usuarios");
                for (org.bson.Document doc : docs) {
                    String b64 = extraerBase64DeDocumento(doc);
                    if (b64 != null) return b64;
                }
            } catch (Exception ignored) {}
        }

        if (usuarioRepository != null) {
            try {
                Optional<Usuario> optUser = usuarioRepository.findByRfc(idKey.toUpperCase())
                        .or(() -> usuarioRepository.findById(idKey))
                        .or(() -> usuarioRepository.findByUid(idKey));
                if (optUser.isPresent()) {
                    Usuario u = optUser.get();
                    if (u.getFotoBase64() != null && ImageOptimizer.esBase64Imagen(u.getFotoBase64())) {
                        return ImageOptimizer.normalizarDataUri(u.getFotoBase64());
                    }
                    if (u.getFotoUrl() != null && ImageOptimizer.esBase64Imagen(u.getFotoUrl())) {
                        return ImageOptimizer.normalizarDataUri(u.getFotoUrl());
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    /**
     * Busca exhaustivamente la fotografía en Base64 de un alumno en MongoDB,
     * soportando matrículas almacenadas como String o Number (Long), registros duplicados
     * y cualquier campo donde se haya guardado la imagen (fotoBase64, fotoUrl, foto_url, foto, etc.).
     */
    private String buscarBase64AlumnoEnMongo(String idKey) {
        if (idKey == null || idKey.isBlank()) return null;

        // 1. Búsqueda directa en documentos BSON crudos con soporte para String y Long y múltiples coincidencias
        if (mongoTemplate != null) {
            try {
                List<org.springframework.data.mongodb.core.query.Criteria> crits = new ArrayList<>();
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("ncontrol").is(idKey));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("matricula").is(idKey));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("_id").is(idKey));
                crits.add(org.springframework.data.mongodb.core.query.Criteria.where("curp").is(idKey.toUpperCase()));
                try {
                    long numKey = Long.parseLong(idKey);
                    crits.add(org.springframework.data.mongodb.core.query.Criteria.where("ncontrol").is(numKey));
                    crits.add(org.springframework.data.mongodb.core.query.Criteria.where("matricula").is(numKey));
                } catch (NumberFormatException ignored) {}

                org.springframework.data.mongodb.core.query.Query q = new org.springframework.data.mongodb.core.query.Query(
                        new org.springframework.data.mongodb.core.query.Criteria().orOperator(crits.toArray(new org.springframework.data.mongodb.core.query.Criteria[0]))
                );
                List<org.bson.Document> docs = mongoTemplate.find(q, org.bson.Document.class, "alumnos");
                for (org.bson.Document doc : docs) {
                    String b64 = extraerBase64DeDocumento(doc);
                    if (b64 != null) return b64;
                }
            } catch (Exception ignored) {}
        }

        // 2. Fallback por AlumnoRepository
        if (alumnoRepository != null) {
            try {
                Optional<Alumno> optAlumno = alumnoRepository.findFirstByNcontrolOrMatricula(idKey, idKey)
                        .or(() -> alumnoRepository.findById(idKey))
                        .or(() -> alumnoRepository.findFirstByCurp(idKey));
                if (optAlumno.isPresent()) {
                    return optAlumno.get().obtenerRespaldoBase64();
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String extraerBase64DeDocumento(org.bson.Document doc) {
        if (doc == null) return null;
        String[] camposPrioritarios = {"fotoBase64", "foto_base64", "fotoUrl", "foto_url", "foto", "imagen", "avatar", "photo"};
        for (String campo : camposPrioritarios) {
            Object val = doc.get(campo);
            if (val instanceof String s && ImageOptimizer.esBase64Imagen(s)) {
                return ImageOptimizer.normalizarDataUri(s);
            }
        }
        // Revisar cualquier otro campo String del documento por si se importó con otro nombre de columna
        for (String key : doc.keySet()) {
            Object val = doc.get(key);
            if (val instanceof String s && ImageOptimizer.esBase64Imagen(s)) {
                return ImageOptimizer.normalizarDataUri(s);
            }
        }
        return null;
    }

    private File buscarArchivoEnDisco(String safeCat, String cleanNombre) {
        List<File> baseDirs = new ArrayList<>();
        baseDirs.add(new File(ImageOptimizer.getUploadDir()));
        baseDirs.add(new File("/app/uploads"));
        baseDirs.add(new File(System.getProperty("user.dir"), "uploads"));
        baseDirs.add(new File(System.getProperty("java.io.tmpdir"), "cbtis_uploads"));

        for (File base : baseDirs) {
            if (base == null || !base.exists()) continue;
            try {
                File folder = new File(base, safeCat).getCanonicalFile();
                if (!folder.exists()) continue;

                File target = new File(folder, cleanNombre).getCanonicalFile();
                if (target.getPath().startsWith(folder.getPath() + File.separator)
                        && target.exists() && target.isFile() && target.length() > 0) {
                    return target;
                }

                String baseSinExt = cleanNombre.replaceAll("\\.[^.]+$", "");
                for (String ext : new String[]{".jpg", ".png", ".jpeg", ".webp", ".JPG", ".PNG", ".JPEG"}) {
                    File alt = new File(folder, baseSinExt + ext).getCanonicalFile();
                    if (alt.getPath().startsWith(folder.getPath() + File.separator)
                            && alt.exists() && alt.isFile() && alt.length() > 0) {
                        return alt;
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private MediaType inferirMediaType(String nombreArchivo) {
        String lower = nombreArchivo.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF;
        if (lower.endsWith(".webp")) return MediaType.valueOf("image/webp");
        return MediaType.IMAGE_JPEG;
    }
}
