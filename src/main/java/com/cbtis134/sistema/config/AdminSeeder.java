package com.cbtis134.sistema.config;

import com.cbtis134.sistema.controller.AlumnoController;
import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.Usuario;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.UsuarioRepository;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class AdminSeeder implements ApplicationRunner {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AlumnoRepository alumnoRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        System.out.println("=== [SEEDER SEGURA] Verificando usuarios iniciales y configuración del sistema... ===");

        try {
            seederUsuarios();
            seederCalendario();
            sanitizarRegistrosExistentes();
            seederConfiguracion();

            System.out.println("=== [SEEDER SEGURA] Verificación de sistema completada sin afectar registros existentes. ===");

        } catch (Exception e) {
            System.err.println("=== [SEEDER SEGURA] Error durante la inicialización: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private String sanitizarSinAcentos(String s) {
        if (s == null) return "";
        String sinAcentos = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.replaceAll("[^\\x20-\\x7E]", "").replaceAll("\\s+", " ").trim().toUpperCase();
    }

    private void sanitizarRegistrosExistentes() {
        try {
            List<Document> docsAlumnos = mongoTemplate.findAll(Document.class, "alumnos");
            int total = docsAlumnos.size();
            int conB64 = 0;
            int enDisco = 0;
            int restauradosDisco = 0;
            int respaldadosMongo = 0;

            for (Document doc : docsAlumnos) {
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
                if (b64 == null) {
                    for (String k : doc.keySet()) {
                        Object val = doc.get(k);
                        if (val instanceof String s && ImageOptimizer.esBase64Imagen(s)) {
                            b64 = ImageOptimizer.normalizarDataUri(s);
                            break;
                        }
                    }
                }

                String rutaEsperada = "/uploads/alumnos/" + mat + ".jpg";
                boolean existeFisico = ImageOptimizer.existeArchivoEnDisco(rutaEsperada);

                if (b64 != null) {
                    conB64++;
                    if (!existeFisico) {
                        if (ImageOptimizer.restaurarArchivoEnDisco("alumnos", mat + ".jpg", b64)) {
                            restauradosDisco++;
                            existeFisico = true;
                        }
                    }
                    Object actualB64 = doc.get("fotoBase64");
                    if (!(actualB64 instanceof String sAct) || !ImageOptimizer.esBase64Imagen(sAct)) {
                        doc.put("fotoBase64", ImageOptimizer.optimizarFotoPerfil(b64));
                        doc.put("fotoUrl", rutaEsperada);
                        mongoTemplate.save(doc, "alumnos");
                    }
                } else if (existeFisico) {
                    String rec = ImageOptimizer.leerArchivoDiscoComoBase64(rutaEsperada);
                    if (rec != null) {
                        doc.put("fotoBase64", rec);
                        doc.put("fotoUrl", rutaEsperada);
                        mongoTemplate.save(doc, "alumnos");
                        respaldadosMongo++;
                        conB64++;
                    }
                }
                if (existeFisico) enDisco++;
            }
            System.out.println("=== [FOTO SYNC ALUMNOS] Total BD: " + total + " | Con Base64 en Mongo: " + conB64
                    + " | Con archivo en disco: " + enDisco + " | Restaurados Mongo->Disco: " + restauradosDisco
                    + " | Respaldados Disco->Mongo: " + respaldadosMongo + " ===");

            // Sincronización equivalente para personal y docentes (colección usuarios)
            List<Document> docsUsuarios = mongoTemplate.findAll(Document.class, "usuarios");
            int totalU = docsUsuarios.size();
            int conB64U = 0, enDiscoU = 0, restDiscoU = 0, respMongoU = 0;
            for (Document doc : docsUsuarios) {
                Object idObj = doc.get("rfc") != null && !String.valueOf(doc.get("rfc")).isBlank() ? doc.get("rfc")
                        : (doc.get("uid") != null && !String.valueOf(doc.get("uid")).isBlank() ? doc.get("uid") : doc.get("_id"));
                String idArch = idObj != null ? String.valueOf(idObj).trim() : "";
                if (idArch.isEmpty()) continue;

                String b64 = null;
                for (String campo : new String[]{"fotoBase64", "foto_base64", "fotoUrl", "foto_url", "foto", "imagen", "avatar"}) {
                    Object val = doc.get(campo);
                    if (val instanceof String s && ImageOptimizer.esBase64Imagen(s)) {
                        b64 = ImageOptimizer.normalizarDataUri(s);
                        break;
                    }
                }
                String rutaEsperada = "/uploads/usuarios/" + idArch + ".jpg";
                boolean existeFisico = ImageOptimizer.existeArchivoEnDisco(rutaEsperada);

                if (b64 != null) {
                    conB64U++;
                    if (!existeFisico) {
                        if (ImageOptimizer.restaurarArchivoEnDisco("usuarios", idArch + ".jpg", b64)) {
                            restDiscoU++;
                            existeFisico = true;
                        }
                    }
                    Object actualB64 = doc.get("fotoBase64");
                    if (!(actualB64 instanceof String sAct) || !ImageOptimizer.esBase64Imagen(sAct)) {
                        doc.put("fotoBase64", ImageOptimizer.optimizarFotoPerfil(b64));
                        doc.put("fotoUrl", rutaEsperada);
                        mongoTemplate.save(doc, "usuarios");
                    }
                } else if (existeFisico) {
                    String rec = ImageOptimizer.leerArchivoDiscoComoBase64(rutaEsperada);
                    if (rec != null) {
                        doc.put("fotoBase64", rec);
                        doc.put("fotoUrl", rutaEsperada);
                        mongoTemplate.save(doc, "usuarios");
                        respMongoU++;
                        conB64U++;
                    }
                }
                if (existeFisico) enDiscoU++;
            }
            System.out.println("=== [FOTO SYNC USUARIOS] Total BD: " + totalU + " | Con Base64 en Mongo: " + conB64U
                    + " | Con archivo en disco: " + enDiscoU + " | Restaurados Mongo->Disco: " + restDiscoU
                    + " | Respaldados Disco->Mongo: " + respMongoU + " ===");
        } catch (Exception e) {
            System.err.println("=== [FOTO SYNC ALUMNOS] Aviso en sincronización inicial: " + e.getMessage());
        }
    }

    private String obtenerVarEnv(String... nombres) {
        for (String n : nombres) {
            String val = System.getenv(n);
            if (val != null && !val.trim().isEmpty()) {
                String limpio = val.trim();
                if ((limpio.startsWith("\"") && limpio.endsWith("\"")) || (limpio.startsWith("'") && limpio.endsWith("'"))) {
                    if (limpio.length() >= 2) {
                        limpio = limpio.substring(1, limpio.length() - 1).trim();
                    }
                }
                if (!limpio.isEmpty()) return limpio;
            }
        }
        return null;
    }

    private void seederUsuarios() {
        String adminEmail    = obtenerVarEnv("ADMIN_EMAIL", "ADMIN_USER", "ADMIN_MAIL", "APP_ADMIN_EMAIL");
        String adminPassword = obtenerVarEnv("ADMIN_PASSWORD", "ADMIN_PASS", "APP_ADMIN_PASS");

        if (adminEmail == null || adminPassword == null) {
            System.err.println("-> [SEEDER] ⚠️ ADMIN_EMAIL / ADMIN_PASSWORD no configurados en variables de entorno.");
            if (usuarioRepository.count() == 0) {
                System.err.println("-> [SEEDER] ⚠️ LA BASE DE DATOS TIENE 0 USUARIOS. Configura ADMIN_EMAIL y ADMIN_PASSWORD en Coolify para acceder.");
            }
        } else {
            Usuario admin = usuarioRepository.findByCorreoIgnoreCase(adminEmail)
                    .or(() -> usuarioRepository.findByCorreo(adminEmail))
                    .orElse(null);

            if (admin == null) {
                admin = new Usuario();
                admin.setUid(UUID.randomUUID().toString());
                admin.setCorreo(adminEmail.toLowerCase());
                admin.setPassword(passwordEncoder.encode(adminPassword));
                admin.setNombre("ADMINISTRADOR PRINCIPAL");
                admin.setRol("ADMIN");
                admin.setEstatus("Activo");
                admin.setUltimoAcceso("Inicializado");
                admin.setPermisos(Arrays.asList("ALL"));
                usuarioRepository.save(admin);
                System.out.println("-> [SEEDER] Admin Principal creado e inicializado con éxito: " + adminEmail);
            } else {
                admin.setPassword(passwordEncoder.encode(adminPassword));
                admin.setRol("ADMIN");
                admin.setEstatus("Activo");
                usuarioRepository.save(admin);
                System.out.println("-> [SEEDER] Contraseña de Admin Principal sincronizada exitosamente con la variable ADMIN_PASSWORD: " + adminEmail);
            }
        }

        // Solo sembrar usuarios de muestra si la base está vacía Y existen credenciales de entorno
        if (usuarioRepository.count() <= 1 && adminEmail != null) {
            String passGuardia     = obtenerVarEnv("SEED_GUARDIA_PASS", "GUARDIA_PASS");
            String passPrefecto    = obtenerVarEnv("SEED_PREFECTO_PASS", "PREFECTO_PASS");
            String passOrientacion = obtenerVarEnv("SEED_ORIENTACION_PASS", "ORIENTACION_PASS");

            if (passGuardia == null || passPrefecto == null || passOrientacion == null) {
                System.out.println("-> [SEEDER] Variables SEED_*_PASS no configuradas. Omitiendo usuarios de demostración.");
                return;
            }

            List<UsuarioSeed> usuariosData = Arrays.asList(
                new UsuarioSeed(UUID.randomUUID().toString(), "GUARDIA DEL PLANTEL",      "guardia@cbtis134.edu.mx",     "GUARDIA",     passGuardia),
                new UsuarioSeed(UUID.randomUUID().toString(), "PREFECTO DEL PLANTEL",     "prefecto@cbtis134.edu.mx",    "PREFECTO",    passPrefecto),
                new UsuarioSeed(UUID.randomUUID().toString(), "ORIENTACION DEL PLANTEL",  "orientacion@cbtis134.edu.mx", "ORIENTACION", passOrientacion)
            );

            for (UsuarioSeed u : usuariosData) {
                if (usuarioRepository.findByCorreo(u.correo).isEmpty()) {
                    Usuario usuario = new Usuario();
                    usuario.setUid(u.uid);
                    usuario.setNombre(u.nombre.toUpperCase());
                    usuario.setCorreo(u.correo);
                    usuario.setRol(u.rol);
                    usuario.setEstatus("Activo");
                    usuario.setPassword(passwordEncoder.encode(u.password));
                    usuarioRepository.save(usuario);
                    System.out.println("-> Usuario operativo creado: " + u.correo + " (" + u.rol + ")");
                }
            }
        }
    }

    private void seederCalendario() {
        String col = "calendario";
        guardarSiNoExiste(col, "EVT_20260419_233357", new Document("_id", "EVT_20260419_233357")
                .append("title", "EVALUACIONES DE 3RA UNIDAD")
                .append("start", "2026-04-27")
                .append("end", "2026-04-30")
                .append("allDay", true)
                .append("color", "#7b1b37")
                .append("creadoPor", "ADMIN"));

        guardarSiNoExiste(col, "EVT_20260528_014147", new Document("_id", "EVT_20260528_014147")
                .append("title", "SEMANA DEL ESTUDIANTE TECNOLÓGICO")
                .append("start", "2026-05-25")
                .append("end", "2026-05-30")
                .append("allDay", true)
                .append("color", "#7b1b37")
                .append("creadoPor", "ADMIN"));

        guardarSiNoExiste(col, "EVT_20260419_233415", new Document("_id", "EVT_20260419_233415")
                .append("title", "DIA DEL TRABAJO")
                .append("start", "2026-05-01")
                .append("end", "2026-05-02")
                .append("allDay", true)
                .append("color", "#7b1b37")
                .append("creadoPor", "ADMIN"));
    }

    private void seederConfiguracion() {
        String col = "configuracion";

        List<Document> defaultEspecialidades = new ArrayList<>(Arrays.asList(
                new Document("alias", "PRO").append("turno", "Matutino").append("color", "#0088cc").append("nombre", "PROGRAMACION"),
                new Document("alias", "ARH").append("turno", "Matutino").append("color", "#6f42c1").append("nombre", "ADMINISTRACION DE RECURSOS HUMANOS"),
                new Document("alias", "CON").append("turno", "Matutino").append("color", "#198754").append("nombre", "CONTABILIDAD"),
                new Document("alias", "CST").append("turno", "Matutino").append("color", "#dc3545").append("nombre", "CONSTRUCCION"),
                new Document("alias", "ELE").append("turno", "Matutino").append("color", "#fd7e14").append("nombre", "ELECTRICIDAD"),
                new Document("alias", "OFI").append("turno", "Matutino").append("color", "#0dcaf0").append("nombre", "OFIMATICA")
        ));

        Document docEscolar = mongoTemplate.findById("escolar", Document.class, col);
        if (docEscolar == null) {
            docEscolar = new Document("_id", "escolar")
                    .append("migrado_especialidades_v3", true)
                    .append("especialidades", defaultEspecialidades);
            mongoTemplate.save(docEscolar, col);
        } else if (!Boolean.TRUE.equals(docEscolar.getBoolean("migrado_especialidades_v3"))) {
            List<Document> todosAlumnos = mongoTemplate.findAll(Document.class, "alumnos");
            Set<String> espEnAlumnos = new LinkedHashSet<>();
            for (Document al : todosAlumnos) {
                String esp = al.getString("especialidad");
                if (esp != null && !esp.trim().isEmpty()) {
                    espEnAlumnos.add(sanitizarSinAcentos(esp));
                }
            }

            Set<String> legacyCbtis = Set.of("LABORATORISTA CLINICO", "E.COMMERCE", "INTELIGENCIA ARTIFICIAL", "MECATRONICA");
            List<Document> actuales = docEscolar.getList("especialidades", Document.class, new ArrayList<>());
            List<Document> depuradas = new ArrayList<>();
            Set<String> nombresPresentes = new HashSet<>();

            for (Document espDoc : actuales) {
                String nom = espDoc.getString("nombre");
                if (nom == null) continue;
                String nomUpper = sanitizarSinAcentos(nom);
                if (legacyCbtis.contains(nomUpper) && !espEnAlumnos.contains(nomUpper)) {
                    continue;
                }
                if (nombresPresentes.add(nomUpper)) {
                    espDoc.put("nombre", nomUpper);
                    if (espDoc.getString("alias") != null) {
                        espDoc.put("alias", sanitizarSinAcentos(espDoc.getString("alias")));
                    }
                    depuradas.add(espDoc);
                }
            }

            for (Document defEsp : defaultEspecialidades) {
                String nomDef = defEsp.getString("nombre");
                if ((espEnAlumnos.isEmpty() || espEnAlumnos.contains(nomDef)) && !nombresPresentes.contains(nomDef)) {
                    depuradas.add(defEsp);
                    nombresPresentes.add(nomDef);
                }
            }

            String[] paleta = {"#7b1b37", "#0088cc", "#198754", "#fd7e14", "#6f42c1", "#dc3545", "#0dcaf0"};
            int colorIdx = 0;
            for (String espAl : espEnAlumnos) {
                if (!nombresPresentes.contains(espAl)) {
                    String alias = espAl.length() >= 4 ? espAl.substring(0, 4) : espAl;
                    depuradas.add(new Document("nombre", espAl)
                            .append("alias", alias)
                            .append("color", paleta[colorIdx % paleta.length])
                            .append("turno", "Matutino"));
                    nombresPresentes.add(espAl);
                    colorIdx++;
                }
            }

            docEscolar.put("especialidades", depuradas);
            docEscolar.put("migrado_especialidades_v3", true);
            mongoTemplate.save(docEscolar, col);
        }

        guardarSiNoExiste(col, "ciclo_escolar", new Document("_id", "ciclo_escolar")
                .append("creado_automaticamente", true)
                .append("actual", "FEB-JUL 2026")
                .append("ciclo_anterior", "AGO-DIC 2025"));

        String nomPlantelEnv = System.getenv("PLANTEL_NOMBRE_CORTO");
        String nomOficialEnv = System.getenv("PLANTEL_NOMBRE_OFICIAL");
        String sloganEnv = System.getenv("PLANTEL_SLOGAN");
        String logoPlantelEnv = System.getenv("PLANTEL_LOGO_URL");
        String logoInicioEnv = System.getenv("PLANTEL_MASCOTA_URL");
        String cctEnv = System.getenv("PLANTEL_CCT");
        String directorEnv = System.getenv("PLANTEL_DIRECTOR");
        String telEnv = System.getenv("PLANTEL_TELEFONO");
        String direccionEnv = System.getenv("PLANTEL_DIRECCION");
        String ciudadEnv = System.getenv("PLANTEL_CIUDAD");

        Document docSistema = mongoTemplate.findById("sistema", Document.class, col);
        if (docSistema == null) {
            docSistema = new Document("_id", "sistema")
                    .append("nombre_plantel", nomPlantelEnv != null && !nomPlantelEnv.isBlank() ? nomPlantelEnv : "CBTIS 134")
                    .append("nombre_oficial_plantel", nomOficialEnv != null && !nomOficialEnv.isBlank() ? nomOficialEnv : "Centro de Bachillerato Tecnológico industrial y de servicios No. 134 \"Nicolás Catalán\"")
                    .append("slogan_plantel", sloganEnv != null ? sloganEnv : "\"POR QUE PRESTIGIO SE GANA CON ESFUERZO... SOMOS CBTIS 134\"")
                    .append("logo_plantel_url", logoPlantelEnv != null && !logoPlantelEnv.isBlank() ? logoPlantelEnv : "/img/logo_aniversario.jpg")
                    .append("logo_inicio_url", logoInicioEnv != null && !logoInicioEnv.isBlank() ? logoInicioEnv : "/img/tigres.png")
                    .append("vigencia_actual", "Agosto 2027")
                    .append("cct_escuela", cctEnv != null ? cctEnv : "12DCT0001L")
                    .append("responsable_orientacion", "MATILDE ABIGAIL GARCIA NAJERA")
                    .append("jefe_personal", "LIC. JUANA MORALES APARICIO")
                    .append("telefono_escuela", telEnv != null ? telEnv : "7474723464")
                    .append("nombre_director", directorEnv != null ? directorEnv : "JOSE MARTÍN RODEA ZUÑIGA")
                    .append("direccion_plantel", direccionEnv != null && !direccionEnv.isBlank() ? direccionEnv : "Carretera Nacional México - Acapulco Km. 275.5, Col. Salubridad, C.P. 39096, Chilpancingo, Guerrero")
                    .append("ciudad_plantel", ciudadEnv != null && !ciudadEnv.isBlank() ? ciudadEnv : "Chilpancingo de los Bravo, Guerrero")
                    .append("ultimaLimpieza", "2026-08-07");
            mongoTemplate.save(docSistema, col);
            System.out.println("-> [configuracion] Registro sembrado: sistema");
        } else {
            boolean mod = false;
            // Sincronizar con variables de entorno del plantel si están definidas en despliegue (Coolify / Docker)
            if (nomPlantelEnv != null && !nomPlantelEnv.isBlank() && !nomPlantelEnv.equals(docSistema.getString("nombre_plantel"))) {
                docSistema.put("nombre_plantel", nomPlantelEnv);
                mod = true;
            }
            if (nomOficialEnv != null && !nomOficialEnv.isBlank() && !nomOficialEnv.equals(docSistema.getString("nombre_oficial_plantel"))) {
                docSistema.put("nombre_oficial_plantel", nomOficialEnv);
                mod = true;
            }
            if (sloganEnv != null && !sloganEnv.equals(docSistema.getString("slogan_plantel"))) {
                docSistema.put("slogan_plantel", sloganEnv);
                mod = true;
            }
            if (logoPlantelEnv != null && !logoPlantelEnv.isBlank() && !logoPlantelEnv.equals(docSistema.getString("logo_plantel_url"))) {
                docSistema.put("logo_plantel_url", logoPlantelEnv);
                mod = true;
            }
            if (logoInicioEnv != null && !logoInicioEnv.isBlank() && !logoInicioEnv.equals(docSistema.getString("logo_inicio_url"))) {
                docSistema.put("logo_inicio_url", logoInicioEnv);
                mod = true;
            }
            if (direccionEnv != null && !direccionEnv.isBlank() && !direccionEnv.equals(docSistema.getString("direccion_plantel"))) {
                docSistema.put("direccion_plantel", direccionEnv);
                mod = true;
            }
            if (ciudadEnv != null && !ciudadEnv.isBlank() && !ciudadEnv.equals(docSistema.getString("ciudad_plantel"))) {
                docSistema.put("ciudad_plantel", ciudadEnv);
                mod = true;
            }
            if (cctEnv != null && !cctEnv.isBlank() && !cctEnv.equals(docSistema.getString("cct_escuela"))) {
                docSistema.put("cct_escuela", cctEnv);
                mod = true;
            }
            if (directorEnv != null && !directorEnv.isBlank() && !directorEnv.equals(docSistema.getString("nombre_director"))) {
                docSistema.put("nombre_director", directorEnv);
                mod = true;
            }
            if (telEnv != null && !telEnv.isBlank() && !telEnv.equals(docSistema.getString("telefono_escuela"))) {
                docSistema.put("telefono_escuela", telEnv);
                mod = true;
            }

            // Valores de fallback por si la base de datos existía pero no contenía los campos
            if (!docSistema.containsKey("nombre_plantel")) { docSistema.put("nombre_plantel", "Control Escolar"); mod = true; }
            if (!docSistema.containsKey("nombre_oficial_plantel")) { docSistema.put("nombre_oficial_plantel", "Centro de Bachillerato Tecnológico Industrial y de Servicios"); mod = true; }
            if (!docSistema.containsKey("slogan_plantel")) { docSistema.put("slogan_plantel", ""); mod = true; }
            if (!docSistema.containsKey("logo_plantel_url")) { docSistema.put("logo_plantel_url", "/img/logo_aniversario.jpg"); mod = true; }
            if (!docSistema.containsKey("logo_inicio_url")) { docSistema.put("logo_inicio_url", "/img/tigres.png"); mod = true; }
            if (!docSistema.containsKey("jefe_personal")) { docSistema.put("jefe_personal", "OFICINA DE PERSONAL"); mod = true; }
            if (!docSistema.containsKey("direccion_plantel") || docSistema.getString("direccion_plantel") == null || docSistema.getString("direccion_plantel").isBlank()) {
                docSistema.put("direccion_plantel", direccionEnv != null && !direccionEnv.isBlank() ? direccionEnv : "");
                mod = true;
            }
            if (!docSistema.containsKey("ciudad_plantel") || docSistema.getString("ciudad_plantel") == null || docSistema.getString("ciudad_plantel").isBlank()) {
                docSistema.put("ciudad_plantel", ciudadEnv != null && !ciudadEnv.isBlank() ? ciudadEnv : "");
                mod = true;
            }
            if (ImageOptimizer.esBase64Imagen(docSistema.getString("logo_plantel_url"))) {
                String b64 = docSistema.getString("logo_plantel_url");
                docSistema.put("logo_plantel_base64", b64);
                docSistema.put("logo_plantel_url", ImageOptimizer.guardarLogoEnDisco(b64, "logo_plantel"));
                mod = true;
            } else if (docSistema.containsKey("logo_plantel_base64") && ImageOptimizer.esBase64Imagen(docSistema.getString("logo_plantel_base64"))) {
                String urlP = docSistema.getString("logo_plantel_url");
                if (urlP != null && urlP.startsWith("/uploads/")) {
                    String cleanName = urlP.substring(urlP.lastIndexOf('/') + 1);
                    int qIdx = cleanName.indexOf('?');
                    if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                    ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, docSistema.getString("logo_plantel_base64"));
                }
            }

            if (ImageOptimizer.esBase64Imagen(docSistema.getString("logo_inicio_url"))) {
                String b64 = docSistema.getString("logo_inicio_url");
                docSistema.put("logo_inicio_base64", b64);
                docSistema.put("logo_inicio_url", ImageOptimizer.guardarLogoEnDisco(b64, "logo_inicio"));
                mod = true;
            } else if (docSistema.containsKey("logo_inicio_base64") && ImageOptimizer.esBase64Imagen(docSistema.getString("logo_inicio_base64"))) {
                String urlI = docSistema.getString("logo_inicio_url");
                if (urlI != null && urlI.startsWith("/uploads/")) {
                    String cleanName = urlI.substring(urlI.lastIndexOf('/') + 1);
                    int qIdx = cleanName.indexOf('?');
                    if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                    ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, docSistema.getString("logo_inicio_base64"));
                }
            }

            if (ImageOptimizer.esBase64Imagen(docSistema.getString("firma_director_url"))) {
                String b64 = docSistema.getString("firma_director_url");
                docSistema.put("firma_director_base64", b64);
                docSistema.put("firma_director_url", ImageOptimizer.guardarLogoEnDisco(b64, "firma_director"));
                mod = true;
            } else if (docSistema.containsKey("firma_director_base64") && ImageOptimizer.esBase64Imagen(docSistema.getString("firma_director_base64"))) {
                String urlF = docSistema.getString("firma_director_url");
                if (urlF != null && urlF.startsWith("/uploads/")) {
                    String cleanName = urlF.substring(urlF.lastIndexOf('/') + 1);
                    int qIdx = cleanName.indexOf('?');
                    if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                    ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, docSistema.getString("firma_director_base64"));
                }
            }

            if (ImageOptimizer.esBase64Imagen(docSistema.getString("sello_institucional_url"))) {
                String b64 = docSistema.getString("sello_institucional_url");
                docSistema.put("sello_institucional_base64", b64);
                docSistema.put("sello_institucional_url", ImageOptimizer.guardarLogoEnDisco(b64, "sello_institucional"));
                mod = true;
            } else if (docSistema.containsKey("sello_institucional_base64") && ImageOptimizer.esBase64Imagen(docSistema.getString("sello_institucional_base64"))) {
                String urlS = docSistema.getString("sello_institucional_url");
                if (urlS != null && urlS.startsWith("/uploads/")) {
                    String cleanName = urlS.substring(urlS.lastIndexOf('/') + 1);
                    int qIdx = cleanName.indexOf('?');
                    if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                    ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, docSistema.getString("sello_institucional_base64"));
                }
            }
            if (mod) {
                mongoTemplate.save(docSistema, col);
                System.out.println("-> [configuracion] Sincronización institucional actualizada en MongoDB");
            }
        }

        // Configuración de WhatsApp — se siembra vacía.
        // El administrador la configura desde el panel: Configuración → WhatsApp.
        guardarSiNoExiste(col, "whatsapp", new Document("_id", "whatsapp")
                .append("tipo_api", "ULTRAMSG")
                .append("token", "")
                .append("instanceId", ""));

    }

    private void guardarSiNoExiste(String coleccion, String id, Document doc) {
        if (mongoTemplate.findById(id, Document.class, coleccion) == null) {
            mongoTemplate.save(doc, coleccion);
            System.out.println("-> [" + coleccion + "] Registro sembrado: " + id);
        }
    }

    private static class UsuarioSeed {
        String uid;
        String nombre;
        String correo;
        String rol;
        String password;

        UsuarioSeed(String uid, String nombre, String correo, String rol, String password) {
            this.uid = uid;
            this.nombre = nombre;
            this.correo = correo;
            this.rol = rol;
            this.password = password;
        }
    }
}
