package com.cbtis134.sistema.controller;

import com.cbtis134.sistema.config.ImageOptimizer;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.HashMap;
import java.util.Map;

@Controller
public class VistaController {

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    /**
     * Control de visualización de la página landing institucional.
     * Por defecto (false): redirige directamente al login para despliegues multi-escuela DGETI.
     * Solo si se define ENABLE_LANDING_PAGE=true se muestra la landing page informativa.
     */
    @Value("${app.landing.enabled:${ENABLE_LANDING_PAGE:${HABILITAR_LANDING_PAGE:false}}}")
    private boolean habilitarLanding;

    private static volatile Map<String, Object> cachedConfigSistema = null;
    private static volatile long cachedConfigSistemaTime = 0;
    private static final long CACHE_TTL_MS = 300_000L; // 5 minutos de caché para evitar consultas redundantes

    public static void invalidarCacheConfig() {
        cachedConfigSistema = null;
        cachedConfigSistemaTime = 0;
    }

    @ModelAttribute("configSistema")
    public Map<String, Object> cargarConfiguracionGlobal(Authentication auth) {
        boolean autenticado = ConfiguracionController.esUsuarioAutenticado(auth);
        boolean esAdmin = ConfiguracionController.esAdministrador(auth);

        if (cachedConfigSistema != null && (System.currentTimeMillis() - cachedConfigSistemaTime) < CACHE_TTL_MS) {
            return ConfiguracionController.filtrarConfiguracionSistema(cachedConfigSistema, autenticado, esAdmin);
        }

        if (mongoTemplate != null) {
            try {
                Document doc = mongoTemplate.findById("sistema", Document.class, "configuracion");
                if (doc != null) {
                    boolean modificado = false;
                    String logoP = doc.getString("logo_plantel_url");
                    if (ImageOptimizer.esBase64Imagen(logoP)) {
                        doc.put("logo_plantel_base64", logoP);
                        doc.put("logo_plantel_url", ImageOptimizer.guardarLogoEnDisco(logoP, "logo_plantel"));
                        modificado = true;
                    } else if (doc.containsKey("logo_plantel_base64") && ImageOptimizer.esBase64Imagen(doc.getString("logo_plantel_base64"))) {
                        String urlP = doc.getString("logo_plantel_url");
                        if (urlP != null && urlP.startsWith("/uploads/")) {
                            String cleanName = urlP.substring(urlP.lastIndexOf('/') + 1);
                            int qIdx = cleanName.indexOf('?');
                            if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                            ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, doc.getString("logo_plantel_base64"));
                        }
                    }

                    String logoI = doc.getString("logo_inicio_url");
                    if (ImageOptimizer.esBase64Imagen(logoI)) {
                        doc.put("logo_inicio_base64", logoI);
                        doc.put("logo_inicio_url", ImageOptimizer.guardarLogoEnDisco(logoI, "logo_inicio"));
                        modificado = true;
                    } else if (doc.containsKey("logo_inicio_base64") && ImageOptimizer.esBase64Imagen(doc.getString("logo_inicio_base64"))) {
                        String urlI = doc.getString("logo_inicio_url");
                        if (urlI != null && urlI.startsWith("/uploads/")) {
                            String cleanName = urlI.substring(urlI.lastIndexOf('/') + 1);
                            int qIdx = cleanName.indexOf('?');
                            if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                            ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, doc.getString("logo_inicio_base64"));
                        }
                    }

                    String firmaD = doc.getString("firma_director_url");
                    if (ImageOptimizer.esBase64Imagen(firmaD)) {
                        doc.put("firma_director_base64", firmaD);
                        doc.put("firma_director_url", ImageOptimizer.guardarLogoEnDisco(firmaD, "firma_director"));
                        modificado = true;
                    } else if (doc.containsKey("firma_director_base64") && ImageOptimizer.esBase64Imagen(doc.getString("firma_director_base64"))) {
                        String urlF = doc.getString("firma_director_url");
                        if (urlF != null && urlF.startsWith("/uploads/")) {
                            String cleanName = urlF.substring(urlF.lastIndexOf('/') + 1);
                            int qIdx = cleanName.indexOf('?');
                            if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                            ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, doc.getString("firma_director_base64"));
                        }
                    }

                    String selloI = doc.getString("sello_institucional_url");
                    if (ImageOptimizer.esBase64Imagen(selloI)) {
                        doc.put("sello_institucional_base64", selloI);
                        doc.put("sello_institucional_url", ImageOptimizer.guardarLogoEnDisco(selloI, "sello_institucional"));
                        modificado = true;
                    } else if (doc.containsKey("sello_institucional_base64") && ImageOptimizer.esBase64Imagen(doc.getString("sello_institucional_base64"))) {
                        String urlS = doc.getString("sello_institucional_url");
                        if (urlS != null && urlS.startsWith("/uploads/")) {
                            String cleanName = urlS.substring(urlS.lastIndexOf('/') + 1);
                            int qIdx = cleanName.indexOf('?');
                            if (qIdx >= 0) cleanName = cleanName.substring(0, qIdx);
                            ImageOptimizer.restaurarArchivoEnDisco("logos", cleanName, doc.getString("sello_institucional_base64"));
                        }
                    }
                    if (modificado) {
                        try {
                            mongoTemplate.save(doc, "configuracion");
                        } catch (Exception ignored) {}
                    }
                    // Guardar en caché sin campos *_base64 y siempre devolver filtrado por privilegios
                    Map<String, Object> sinBase64 = ConfiguracionController.filtrarConfiguracionSistema(doc, true, true);
                    cachedConfigSistema = sinBase64;
                    cachedConfigSistemaTime = System.currentTimeMillis();
                    return ConfiguracionController.filtrarConfiguracionSistema(sinBase64, autenticado, esAdmin);
                }
            } catch (Exception ignored) {}
        }
        Map<String, Object> fallback = new HashMap<>();
        String nomPlantelEnv = System.getenv("PLANTEL_NOMBRE_CORTO");
        String nomOficialEnv = System.getenv("PLANTEL_NOMBRE_OFICIAL");
        String sloganEnv = System.getenv("PLANTEL_SLOGAN");
        String logoPlantelEnv = System.getenv("PLANTEL_LOGO_URL");
        String logoInicioEnv = System.getenv("PLANTEL_MASCOTA_URL");
        String cctEnv = System.getenv("PLANTEL_CCT");
        String telEnv = System.getenv("PLANTEL_TELEFONO");
        String direccionEnv = System.getenv("PLANTEL_DIRECCION");
        String ciudadEnv = System.getenv("PLANTEL_CIUDAD");

        fallback.put("nombre_plantel", nomPlantelEnv != null && !nomPlantelEnv.isBlank() ? nomPlantelEnv : "Control Escolar");
        fallback.put("nombre_oficial_plantel", nomOficialEnv != null && !nomOficialEnv.isBlank() ? nomOficialEnv : "Centro de Bachillerato Tecnológico Industrial y de Servicios");
        fallback.put("slogan_plantel", sloganEnv != null ? sloganEnv : "");
        fallback.put("logo_plantel_url", logoPlantelEnv != null && !logoPlantelEnv.isBlank() ? logoPlantelEnv : "/img/logo_aniversario.jpg");
        fallback.put("logo_inicio_url", logoInicioEnv != null && !logoInicioEnv.isBlank() ? logoInicioEnv : "/img/tigres.png");
        fallback.put("telefono_escuela", telEnv != null ? telEnv : "");
        fallback.put("cct_escuela", cctEnv != null ? cctEnv : "");
        fallback.put("direccion_plantel", direccionEnv != null && !direccionEnv.isBlank() ? direccionEnv : "");
        fallback.put("ciudad_plantel", ciudadEnv != null && !ciudadEnv.isBlank() ? ciudadEnv : "");
        return fallback;
    }

    @GetMapping({"/", "/index", "/landing"})
    public String index(org.springframework.security.core.Authentication auth, Model model) {
        if (!habilitarLanding) {
            return "redirect:/login";
        }
        boolean estaAutenticado = (auth != null && auth.isAuthenticated() && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken));
        model.addAttribute("autenticado", estaAutenticado);
        return "landing";
    }

    @GetMapping("/login")
    public String login(HttpServletRequest request, org.springframework.security.core.Authentication auth) {
        if (auth != null && auth.isAuthenticated() && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)) {
            boolean isPadre = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_PADRE".equalsIgnoreCase(a.getAuthority()));
            if (isPadre) {
                return "redirect:/padre/inicio";
            }
            boolean isGuardia = auth.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().contains("GUARDIA"));
            if (isGuardia) {
                return "redirect:/admin/escaneo";
            }
            return "redirect:/admin/dashboard";
        }
        try {
            request.getSession(true);
        } catch (Exception ignored) {}
        return "auth/login";
    }

    @GetMapping({"/admin", "/admin/"})
    public String redireccionarAdmin(Authentication auth) {
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_PADRE".equalsIgnoreCase(a.getAuthority()))) {
            return "redirect:/padre/inicio";
        }
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().contains("GUARDIA"))) {
            return "redirect:/admin/escaneo";
        }
        return "redirect:/admin/dashboard";
    }

    @GetMapping({"/admin/dashboard", "/dashboard"})
    public String verDashboard() {
        return "admin/dashboard";
    }

    @GetMapping("/admin/alumnos/nuevo")
    public String mostrarFormularioNuevoAlumno() {
        return "admin/nuevo_alumno";
    }

    @GetMapping("/admin/alumnos")
    public String listarAlumnos() {
        return "admin/alumnos";
    }

    @GetMapping({"/admin/escaneo", "/escaneo"})
    public String mostrarEscaneo() {
        return "admin/escaneo";
    }

    @GetMapping("/logout")
    public String cerrarSesionManual(HttpServletRequest request, HttpServletResponse response) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null) {
                new SecurityContextLogoutHandler().logout(request, response, auth);
            }
            jakarta.servlet.http.HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
        } catch (Exception ignored) {}
        SecurityContextHolder.clearContext();
        return "redirect:/login?logout";
    }

    @GetMapping("/admin/pases")
    public String mostrarPases() {
        return "admin/pases";
    }

    @GetMapping("/admin/justificantes")
    public String mostrarJustificantes() {
        return "admin/justificantes";
    }

    @GetMapping("/admin/incidencias/prefectura")
    public String incidenciasPrefectura() {
        return "admin/incidencias_prefectura";
    }

    @GetMapping("/admin/incidencias/orientacion")
    public String incidenciasOrientacion() {
        return "admin/incidencias_orientacion";
    }

    @GetMapping("/admin/alumnos/gestion-archivos")
    public String gestionArchivosExcel() {
        return "admin/gestion_excel";
    }

    @GetMapping({"/admin/alumnos/expediente", "/admin/expediente_alumno"})
    public String expedienteAlumno() {
        return "admin/expediente_alumno";
    }

    @GetMapping("/admin/configuracion")
    public String configuracionEscolar() {
        return "admin/configuracion";
    }

    @GetMapping("/admin/usuarios")
    public String vistaUsuarios() {
        return "admin/usuarios";
    }
    
    @GetMapping("/admin/alumnos/seguimiento-conductual")
    public String vistaSeguimientoConductual() {
        return "admin/seguimiento_conductual"; 
    }

    @GetMapping("/admin/alumnos/monitoreo-salud")
    public String vistaMonitoreoSalud() {
        return "admin/monitoreo_salud";
    }
    
    @GetMapping("/admin/alumnos/credenciales")
    public String vistaCredenciales() {
        return "admin/credenciales";
    }

    @GetMapping("/admin/calificaciones")
    public String vistaCalificacionesAdmin() {
        return "admin/calificaciones";
    }

    @GetMapping("/admin/padres")
    public String vistaPadresAdmin() {
        return "admin/padres";
    }

    @GetMapping("/padre/registro")
    public String vistaRegistroPadre(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)) {
            boolean isPadre = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_PADRE".equalsIgnoreCase(a.getAuthority()));
            if (isPadre) {
                return "redirect:/padre/inicio";
            }
        }
        return "padre/registro";
    }

    @GetMapping({"/padre", "/padre/", "/padre/inicio"})
    public String vistaPortalPadre() {
        return "padre/inicio";
    }
}
