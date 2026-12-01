package com.cbtis134.sistema;

import com.cbtis134.sistema.controller.ConfiguracionController;
import com.cbtis134.sistema.controller.UploadFallbackController;
import com.cbtis134.sistema.model.Usuario;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SecurityHardeningTests {

    private static final String PNG_1X1_BASE64 =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

    private Authentication authConRol(String rol) {
        return new UsernamePasswordAuthenticationToken(
                "test@cbtis134.edu.mx",
                "N/A",
                List.of(new SimpleGrantedAuthority("ROLE_" + rol))
        );
    }

    @Test
    void testConfigSistemaAnonimoOcultaFirmaSelloBase64YPersonalInterno() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("_id", "sistema");
        raw.put("nombre_plantel", "CBTis 134");
        raw.put("nombre_oficial_plantel", "CENTRO DE BACHILLERATO");
        raw.put("slogan_plantel", "Somos CBTis 134");
        raw.put("logo_plantel_url", "/uploads/logos/logo_plantel_123.jpg");
        raw.put("logo_plantel_base64", PNG_1X1_BASE64);
        raw.put("logo_inicio_url", "/uploads/logos/logo_inicio_123.png");
        raw.put("logo_inicio_base64", PNG_1X1_BASE64);
        raw.put("firma_director_url", "/uploads/logos/firma_director_1794412810906.png");
        raw.put("firma_director_base64", PNG_1X1_BASE64);
        raw.put("sello_institucional_url", "/uploads/logos/sello_institucional_1794408687755.png");
        raw.put("sello_institucional_base64", PNG_1X1_BASE64);
        raw.put("nombre_director", "DIRECTOR PRIVADO");
        raw.put("responsable_orientacion", "ORIENTADOR PRIVADO");
        raw.put("jefe_personal", "JEFE PRIVADO");
        raw.put("cct_escuela", "12DCT0001L");
        raw.put("telefono_escuela", "7474723464");
        raw.put("direccion_plantel", "Chilpancingo");
        raw.put("ciudad_plantel", "Chilpancingo, Gro.");
        raw.put("ultimaLimpieza", "2026-11-30");
        raw.put("notificaciones_whatsapp_activas", true);

        Map<String, Object> anonimo = ConfiguracionController.filtrarConfiguracionSistema(raw, false, false);
        assertEquals("CBTis 134", anonimo.get("nombre_plantel"));
        assertEquals("/uploads/logos/logo_plantel_123.jpg", anonimo.get("logo_plantel_url"));
        assertEquals("12DCT0001L", anonimo.get("cct_escuela"));

        // Ningún dato sensible debe aparecer para usuarios no autenticados
        assertFalse(anonimo.containsKey("firma_director_url"));
        assertFalse(anonimo.containsKey("firma_director_base64"));
        assertFalse(anonimo.containsKey("sello_institucional_url"));
        assertFalse(anonimo.containsKey("sello_institucional_base64"));
        assertFalse(anonimo.containsKey("logo_plantel_base64"));
        assertFalse(anonimo.containsKey("logo_inicio_base64"));
        assertFalse(anonimo.containsKey("nombre_director"));
        assertFalse(anonimo.containsKey("responsable_orientacion"));
        assertFalse(anonimo.containsKey("jefe_personal"));
        assertFalse(anonimo.containsKey("ultimaLimpieza"));
        assertFalse(anonimo.containsKey("notificaciones_whatsapp_activas"));

        // Rol operativo no-ADMIN: sin firma, sin sello y sin *_base64
        Map<String, Object> guardia = ConfiguracionController.filtrarConfiguracionSistema(raw, true, false);
        assertFalse(guardia.containsKey("firma_director_url"));
        assertFalse(guardia.containsKey("sello_institucional_url"));
        assertFalse(guardia.containsKey("firma_director_base64"));
        assertFalse(guardia.containsKey("sello_institucional_base64"));
        assertEquals("ORIENTADOR PRIVADO", guardia.get("responsable_orientacion"));

        // Rol ADMIN: conserva URLs de firma/sello pero NUNCA expone *_base64 en JSON
        Map<String, Object> admin = ConfiguracionController.filtrarConfiguracionSistema(raw, true, true);
        assertEquals("/uploads/logos/firma_director_1794412810906.png", admin.get("firma_director_url"));
        assertEquals("/uploads/logos/sello_institucional_1794408687755.png", admin.get("sello_institucional_url"));
        assertFalse(admin.containsKey("firma_director_base64"));
        assertFalse(admin.containsKey("sello_institucional_base64"));
        assertFalse(admin.containsKey("logo_plantel_base64"));
        assertFalse(admin.containsKey("logo_inicio_base64"));
    }

    @Test
    void testConfigWhatsappOcultaCredencialesParaNoAdmin() {
        Map<String, Object> rawWs = new LinkedHashMap<>();
        rawWs.put("tipo_api", "EVOLUTION");
        rawWs.put("apiUrl", "https://wa.internal.local");
        rawWs.put("apiKey", "SECRET_KEY_12345");
        rawWs.put("token", "SECRET_TOKEN_67890");
        rawWs.put("notificaciones_whatsapp_activas", true);
        rawWs.put("plantilla_entrada", "Entrada {nombre}");
        rawWs.put("plantilla_salida", "Salida {nombre}");

        Map<String, Object> noAdmin = ConfiguracionController.filtrarConfiguracionWhatsapp(rawWs, false);
        assertEquals("Entrada {nombre}", noAdmin.get("plantilla_entrada"));
        assertEquals(true, noAdmin.get("notificaciones_whatsapp_activas"));
        assertFalse(noAdmin.containsKey("apiKey"));
        assertFalse(noAdmin.containsKey("token"));
        assertFalse(noAdmin.containsKey("apiUrl"));

        Map<String, Object> admin = ConfiguracionController.filtrarConfiguracionWhatsapp(rawWs, true);
        assertEquals("SECRET_KEY_12345", admin.get("apiKey"));
    }

    @Test
    void testUploadFallbackBloqueaFirmaSelloYFotosSinAutenticacion() {
        Document docSistema = new Document("_id", "sistema")
                .append("firma_director_url", "/uploads/logos/firma_director_1794412810906.png")
                .append("firma_director_base64", PNG_1X1_BASE64)
                .append("sello_institucional_url", "/uploads/logos/sello_institucional_1794408687755.png")
                .append("sello_institucional_base64", PNG_1X1_BASE64);
        UploadFallbackController ctrl = new UploadFallbackController() {
            @Override
            protected Document obtenerDocumentoSistema() {
                return docSistema;
            }
        };

        // 1. Anónimo intentando descargar firma o sello (real o adivinado como sello.png) -> 401
        ResponseEntity<byte[]> respFirmaAnon = ctrl.servirOReconstruirArchivo("logos", "firma_director_1794412810906.png", null);
        assertEquals(HttpStatus.UNAUTHORIZED, respFirmaAnon.getStatusCode());

        ResponseEntity<byte[]> respSelloAdivinadoAnon = ctrl.servirOReconstruirArchivo("logos", "sello.png", null);
        assertEquals(HttpStatus.UNAUTHORIZED, respSelloAdivinadoAnon.getStatusCode());

        // 2. Anónimo intentando descargar fotos de alumnos o personal -> 401
        ResponseEntity<byte[]> respAlumnoAnon = ctrl.servirOReconstruirArchivo("alumnos", "26312051340589.jpg", null);
        assertEquals(HttpStatus.UNAUTHORIZED, respAlumnoAnon.getStatusCode());

        ResponseEntity<byte[]> respUsuarioAnon = ctrl.servirOReconstruirArchivo("usuarios", "RFC123456.jpg", null);
        assertEquals(HttpStatus.UNAUTHORIZED, respUsuarioAnon.getStatusCode());

        // 3. Usuario no-ADMIN (GUARDIA) intentando descargar firma/sello -> 403
        ResponseEntity<byte[]> respFirmaGuardia = ctrl.servirOReconstruirArchivo("logos", "firma_director_1794412810906.png", authConRol("GUARDIA"));
        assertEquals(HttpStatus.FORBIDDEN, respFirmaGuardia.getStatusCode());

        // 4. ADMIN intentando adivinar nombre genérico sello.png cuando el archivo configurado es otro -> 404
        ResponseEntity<byte[]> respSelloGenericoAdmin = ctrl.servirOReconstruirArchivo("logos", "sello.png", authConRol("ADMIN"));
        assertEquals(HttpStatus.NOT_FOUND, respSelloGenericoAdmin.getStatusCode());

        // 5. ADMIN con nombre exacto configurado -> 200 OK y Cache-Control privado sin almacenamiento
        ResponseEntity<byte[]> respSelloExactoAdmin = ctrl.servirOReconstruirArchivo("logos", "sello_institucional_1794408687755.png", authConRol("ADMIN"));
        assertEquals(HttpStatus.OK, respSelloExactoAdmin.getStatusCode());
        assertNotNull(respSelloExactoAdmin.getBody());
        assertTrue(respSelloExactoAdmin.getBody().length > 0);
        String cc = respSelloExactoAdmin.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL);
        assertNotNull(cc);
        assertTrue(cc.contains("private") && cc.contains("no-store"));

        // 6. Path traversal bloqueado -> 400
        ResponseEntity<byte[]> respTraversal = ctrl.servirOReconstruirArchivo("logos", "../secret.png", authConRol("ADMIN"));
        assertEquals(HttpStatus.BAD_REQUEST, respTraversal.getStatusCode());

        // 7. Logo público del plantel sigue accesible para landing/login
        ResponseEntity<byte[]> respLogoPublico = ctrl.servirOReconstruirArchivo("logos", "logo_plantel.jpg", null);
        assertEquals(HttpStatus.OK, respLogoPublico.getStatusCode());

        // Limpiar archivo temporal restaurado en disco durante el test
        new java.io.File(new java.io.File(com.cbtis134.sistema.config.ImageOptimizer.getUploadDir(), "logos"), "sello_institucional_1794408687755.png").delete();
    }

    @Test
    void testUsuarioNuncaSerializaPasswordHashEnJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Usuario u = new Usuario();
        u.setCorreo("admin@cbtis134.edu.mx");
        u.setNombre("ADMIN");
        u.setPassword("$2a$12$supersecrethashvalue");

        String json = mapper.writeValueAsString(u);
        assertFalse(json.contains("supersecrethashvalue"));
        assertFalse(json.contains("\"password\""));

        // Debe seguir permitiendo deserializar password en peticiones POST/PUT
        Usuario deserializado = mapper.readValue("{\"correo\":\"a@b.com\",\"password\":\"MiPass123\"}", Usuario.class);
        assertEquals("MiPass123", deserializado.getPassword());
    }
}
