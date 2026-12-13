package com.cbtis134.sistema.service;

import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.PadreFamilia;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.PadreFamiliaRepository;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Lógica de negocio, validación de identidad de 3 llaves y control anti-IDOR
 * para cuentas de Padres de Familia / Tutores.
 */
@Service
public class PadreFamiliaService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String ERROR_IDENTIDAD_GENERICO =
            "Los datos ingresados no coinciden con nuestros registros escolares. " +
            "Verifica el número de control, CURP y teléfono del tutor registrado en Control Escolar.";

    private static final List<String> CLAVES_TELEFONO_TUTOR = List.of(
            "telefono", "celular", "tel", "telefono2", "telefono_secundario",
            "tel_madre", "tel_padre", "telefonoTutor", "teltutor"
    );

    private final PadreFamiliaRepository padreRepository;
    private final AlumnoRepository alumnoRepository;
    private final PasswordEncoder passwordEncoder;
    private final MongoTemplate mongoTemplate;

    @Autowired
    public PadreFamiliaService(
            PadreFamiliaRepository padreRepository,
            AlumnoRepository alumnoRepository,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) MongoTemplate mongoTemplate) {
        this.padreRepository = padreRepository;
        this.alumnoRepository = alumnoRepository;
        this.passwordEncoder = passwordEncoder;
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Normaliza un teléfono mexicano a 10 dígitos (eliminando espacios, guiones y prefijos +52 / 521 / 044).
     * Retorna null si no es posible obtener exactamente 10 dígitos válidos.
     */
    public static String normalizarTelefono10(String raw) {
        if (raw == null) return null;
        String digitos = raw.replaceAll("\\D", "");
        if (digitos.length() == 10) {
            return digitos;
        }
        if (digitos.length() > 10 && digitos.length() <= 13) {
            return digitos.substring(digitos.length() - 10);
        }
        return null;
    }

    public boolean coincideTelefonoTutor(Alumno alumno, String telefono10) {
        if (alumno == null || telefono10 == null || telefono10.length() != 10) {
            return false;
        }
        String telPrincipal = normalizarTelefono10(alumno.getTeltutor());
        if (telefono10.equals(telPrincipal)) {
            return true;
        }
        Map<String, Object> tutorMap = alumno.getTutor();
        if (tutorMap != null) {
            for (String clave : CLAVES_TELEFONO_TUTOR) {
                Object val = tutorMap.get(clave);
                if (val != null) {
                    String telNorm = normalizarTelefono10(String.valueOf(val));
                    if (telefono10.equals(telNorm)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public Optional<Alumno> buscarAlumnoPorNcontrol(String ncontrolRaw) {
        if (ncontrolRaw == null || ncontrolRaw.isBlank()) {
            return Optional.empty();
        }
        String limpio = ncontrolRaw.trim().toUpperCase(Locale.ROOT);
        Optional<Alumno> directo = alumnoRepository.findFirstByNcontrolOrMatricula(limpio, limpio);
        if (directo.isPresent()) {
            return directo;
        }
        if (mongoTemplate != null) {
            try {
                List<Criteria> crits = new ArrayList<>();
                crits.add(Criteria.where("ncontrol").is(limpio));
                crits.add(Criteria.where("matricula").is(limpio));
                try {
                    long num = Long.parseLong(limpio);
                    crits.add(Criteria.where("ncontrol").is(num));
                    crits.add(Criteria.where("matricula").is(num));
                } catch (NumberFormatException ignored) {}

                Query q = new Query(new Criteria().orOperator(crits.toArray(new Criteria[0])));
                Document doc = mongoTemplate.findOne(q, Document.class, "alumnos");
                if (doc != null) {
                    return Optional.of(mongoTemplate.getConverter().read(Alumno.class, doc));
                }
            } catch (Exception ignored) {}
        }
        return Optional.empty();
    }

    public Alumno validarIdentidadHijo(String ncontrolRaw, String curpRaw, String telefono10) {
        if (ncontrolRaw == null || ncontrolRaw.isBlank() || curpRaw == null || curpRaw.isBlank() || telefono10 == null) {
            throw new IllegalArgumentException(ERROR_IDENTIDAD_GENERICO);
        }
        Alumno alumno = buscarAlumnoPorNcontrol(ncontrolRaw)
                .orElseThrow(() -> new IllegalArgumentException(ERROR_IDENTIDAD_GENERICO));

        String curpIngresada = curpRaw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        String curpRegistrada = alumno.getCurp() != null
                ? alumno.getCurp().trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT)
                : "";

        if (curpRegistrada.isEmpty() || !curpRegistrada.equals(curpIngresada)) {
            throw new IllegalArgumentException(ERROR_IDENTIDAD_GENERICO);
        }

        if (!coincideTelefonoTutor(alumno, telefono10)) {
            throw new IllegalArgumentException(ERROR_IDENTIDAD_GENERICO);
        }

        return alumno;
    }

    public PadreFamilia registrarPadre(
            String telefonoRaw,
            String ncontrolRaw,
            String curpRaw,
            String passwordRaw,
            String nombreOpcional) {

        String telefono10 = normalizarTelefono10(telefonoRaw);
        if (telefono10 == null) {
            throw new IllegalArgumentException("Ingresa un número de teléfono válido a 10 dígitos.");
        }
        if (passwordRaw == null || passwordRaw.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }
        if (padreRepository.existsByTelefono(telefono10)) {
            throw new IllegalArgumentException("Ya existe una cuenta registrada con este número de teléfono. Inicia sesión con tu contraseña.");
        }

        Alumno alumno = validarIdentidadHijo(ncontrolRaw, curpRaw, telefono10);
        String ncontrolCanonico = obtenerNcontrolCanonico(alumno, ncontrolRaw);

        PadreFamilia padre = new PadreFamilia();
        padre.setTelefono(telefono10);
        padre.setPassword(passwordEncoder.encode(passwordRaw));
        padre.setActivo(true);
        padre.setHijosNcontrol(new ArrayList<>(List.of(ncontrolCanonico)));
        padre.setFechaRegistro(LocalDateTime.now().format(TS_FMT));

        String nombreResuelto = resolverNombreTutor(alumno, nombreOpcional);
        padre.setNombre(nombreResuelto);

        return padreRepository.save(padre);
    }

    private String resolverNombreTutor(Alumno alumno, String nombreOpcional) {
        if (alumno != null) {
            if (alumno.getNombretutor() != null && !alumno.getNombretutor().isBlank()) {
                return alumno.getNombretutor().trim().toUpperCase(Locale.ROOT);
            }
            Map<String, Object> tutorMap = alumno.getTutor();
            if (tutorMap != null) {
                for (String key : List.of("nombre", "nombre_tutor", "nombreTutor", "tutor")) {
                    Object val = tutorMap.get(key);
                    if (val != null && !String.valueOf(val).isBlank()) {
                        return String.valueOf(val).trim().toUpperCase(Locale.ROOT);
                    }
                }
            }
        }
        if (nombreOpcional != null && !nombreOpcional.isBlank()) {
            return nombreOpcional.trim().toUpperCase(Locale.ROOT);
        }
        return "PADRE / TUTOR";
    }

    public PadreFamilia vincularHijo(String telefonoPadre, String ncontrolRaw, String curpRaw) {
        String telefono10 = normalizarTelefono10(telefonoPadre);
        if (telefono10 == null) {
            throw new IllegalArgumentException("Sesión de tutor inválida.");
        }
        PadreFamilia padre = padreRepository.findByTelefono(telefono10)
                .filter(PadreFamilia::isActivo)
                .orElseThrow(() -> new AccessDeniedException("Cuenta de padre no encontrada o inactiva."));

        Alumno alumno = validarIdentidadHijo(ncontrolRaw, curpRaw, telefono10);
        String ncontrolCanonico = obtenerNcontrolCanonico(alumno, ncontrolRaw);

        List<String> hijos = padre.getHijosNcontrol();
        if (hijos.stream().noneMatch(h -> h.equalsIgnoreCase(ncontrolCanonico))) {
            hijos.add(ncontrolCanonico);
            padre.setHijosNcontrol(hijos);
            return padreRepository.save(padre);
        }
        return padre;
    }

    public void verificarPertenenciaHijo(PadreFamilia padre, String ncontrol) {
        if (padre == null || !padre.isActivo() || ncontrol == null || ncontrol.isBlank()) {
            throw new AccessDeniedException("No tienes autorización para consultar este expediente.");
        }
        String target = ncontrol.trim().toUpperCase(Locale.ROOT);
        boolean autorizado = padre.getHijosNcontrol().stream()
                .filter(Objects::nonNull)
                .anyMatch(h -> h.trim().toUpperCase(Locale.ROOT).equals(target));
        if (!autorizado) {
            throw new AccessDeniedException("No tienes autorización para consultar este expediente.");
        }
    }

    public void actualizarUltimoAcceso(String telefono) {
        String tel10 = normalizarTelefono10(telefono);
        if (tel10 == null) return;
        try {
            padreRepository.findByTelefono(tel10).ifPresent(p -> {
                p.setUltimoAcceso(LocalDateTime.now().format(TS_FMT));
                padreRepository.save(p);
            });
        } catch (Exception ignored) {}
    }

    public String obtenerNcontrolCanonico(Alumno alumno, String fallback) {
        String nc = alumno.getNcontrol() != null ? alumno.getNcontrol().trim() : "";
        if (nc.isEmpty() && fallback != null) {
            nc = fallback.trim();
        }
        return nc.toUpperCase(Locale.ROOT);
    }

    public void aplicarDatosTutorEnAlumno(Alumno alumno, String nombreTutor, String telTutor) {
        if (alumno == null) return;
        String nombreLimpio = nombreTutor != null ? nombreTutor.trim().toUpperCase(Locale.ROOT) : "";
        String tel10 = normalizarTelefono10(telTutor);
        if (!nombreLimpio.isBlank()) {
            alumno.setNombretutor(nombreLimpio);
        }
        if (tel10 != null) {
            alumno.setTeltutor(tel10);
        }
        if (alumno.getTutor() != null) {
            Map<String, Object> tutorMap = new LinkedHashMap<>(alumno.getTutor());
            if (!nombreLimpio.isBlank()) {
                tutorMap.put("nombre", nombreLimpio);
            }
            if (tel10 != null) {
                tutorMap.put("telefono", tel10);
            }
            alumno.setTutor(tutorMap);
        }
    }

    public void sincronizarTutorEnAlumno(PadreFamilia padre, Alumno alumno) {
        if (padre == null || alumno == null) return;
        aplicarDatosTutorEnAlumno(alumno, padre.getNombre(), padre.getTelefono());
        alumnoRepository.save(alumno);
    }

    public void sincronizarTutorHaciaAlumnos(PadreFamilia padre) {
        if (padre == null || padre.getHijosNcontrol() == null) return;
        for (String nc : padre.getHijosNcontrol()) {
            if (nc == null || nc.isBlank()) continue;
            buscarAlumnoPorNcontrol(nc).ifPresent(al -> sincronizarTutorEnAlumno(padre, al));
        }
    }

    public void sincronizarAlumnoHaciaTutor(Alumno alumno, String telAnterior) {
        if (alumno == null) return;
        String ncontrol = obtenerNcontrolCanonico(alumno, null);
        String matricula = alumno.getMatricula() != null ? alumno.getMatricula().trim().toUpperCase(Locale.ROOT) : "";
        String nuevoNombre = alumno.getNombretutor() != null ? alumno.getNombretutor().trim().toUpperCase(Locale.ROOT) : "";
        String nuevoTel10 = normalizarTelefono10(alumno.getTeltutor());
        String viejoTel10 = normalizarTelefono10(telAnterior);

        if (nuevoNombre.isBlank() && nuevoTel10 == null) {
            return;
        }

        Map<String, PadreFamilia> vinculados = new LinkedHashMap<>();
        if (!ncontrol.isBlank()) {
            List<PadreFamilia> porNc = padreRepository.findByHijosNcontrolContaining(ncontrol);
            if (porNc != null) {
                for (PadreFamilia p : porNc) {
                    if (p != null) vinculados.put(keyPadre(p), p);
                }
            }
        }
        if (!matricula.isBlank() && !matricula.equals(ncontrol)) {
            List<PadreFamilia> porMat = padreRepository.findByHijosNcontrolContaining(matricula);
            if (porMat != null) {
                for (PadreFamilia p : porMat) {
                    if (p != null) vinculados.put(keyPadre(p), p);
                }
            }
        }
        if (vinculados.isEmpty() && viejoTel10 != null) {
            padreRepository.findByTelefono(viejoTel10).ifPresent(p -> vinculados.put(keyPadre(p), p));
        }
        if (vinculados.isEmpty() && nuevoTel10 != null) {
            padreRepository.findByTelefono(nuevoTel10).ifPresent(p -> vinculados.put(keyPadre(p), p));
        }

        for (PadreFamilia padre : vinculados.values()) {
            if (nuevoTel10 != null && !nuevoTel10.equals(padre.getTelefono())) {
                Optional<PadreFamilia> duenoNuevo = padreRepository.findByTelefono(nuevoTel10);
                if (duenoNuevo.isPresent() && !Objects.equals(duenoNuevo.get().getId(), padre.getId())) {
                    List<String> hijosOrigen = new ArrayList<>();
                    for (String h : padre.getHijosNcontrol()) {
                        String hu = h != null ? h.trim().toUpperCase(Locale.ROOT) : "";
                        if (!hu.equals(ncontrol) && (matricula.isBlank() || !hu.equals(matricula))) {
                            hijosOrigen.add(h);
                        }
                    }
                    padre.setHijosNcontrol(hijosOrigen);
                    padreRepository.save(padre);

                    PadreFamilia destino = duenoNuevo.get();
                    boolean agregado = false;
                    if (!ncontrol.isBlank() && destino.getHijosNcontrol().stream().noneMatch(h -> h.equalsIgnoreCase(ncontrol))) {
                        List<String> hijosDest = new ArrayList<>(destino.getHijosNcontrol());
                        hijosDest.add(ncontrol);
                        destino.setHijosNcontrol(hijosDest);
                        agregado = true;
                    }
                    boolean cambioNombreDest = !nuevoNombre.isBlank() && !nuevoNombre.equals(destino.getNombre());
                    if (cambioNombreDest) {
                        destino.setNombre(nuevoNombre);
                    }
                    if (agregado || cambioNombreDest) {
                        destino = padreRepository.save(destino);
                    }
                    if (cambioNombreDest) {
                        sincronizarHermanos(destino, ncontrol);
                    }
                } else {
                    padre.setTelefono(nuevoTel10);
                    if (!nuevoNombre.isBlank()) {
                        padre.setNombre(nuevoNombre);
                    }
                    if (!ncontrol.isBlank() && padre.getHijosNcontrol().stream().noneMatch(h -> h.equalsIgnoreCase(ncontrol))) {
                        List<String> hijos = new ArrayList<>(padre.getHijosNcontrol());
                        hijos.add(ncontrol);
                        padre.setHijosNcontrol(hijos);
                    }
                    PadreFamilia guardado = padreRepository.save(padre);
                    sincronizarHermanos(guardado, ncontrol);
                }
            } else {
                boolean cambioNombre = !nuevoNombre.isBlank() && !nuevoNombre.equals(padre.getNombre());
                boolean faltaHijo = !ncontrol.isBlank() && padre.getHijosNcontrol().stream().noneMatch(h -> h.equalsIgnoreCase(ncontrol));
                if (cambioNombre) {
                    padre.setNombre(nuevoNombre);
                }
                if (faltaHijo) {
                    List<String> hijos = new ArrayList<>(padre.getHijosNcontrol());
                    hijos.add(ncontrol);
                    padre.setHijosNcontrol(hijos);
                }
                if (cambioNombre || faltaHijo) {
                    PadreFamilia guardado = padreRepository.save(padre);
                    if (cambioNombre) {
                        sincronizarHermanos(guardado, ncontrol);
                    }
                }
            }
        }
    }

    private void sincronizarHermanos(PadreFamilia padre, String ncontrolOmitir) {
        if (padre == null || padre.getHijosNcontrol() == null) return;
        for (String nc : padre.getHijosNcontrol()) {
            if (nc == null || nc.isBlank()) continue;
            if (ncontrolOmitir != null && !ncontrolOmitir.isBlank() && nc.trim().equalsIgnoreCase(ncontrolOmitir.trim())) {
                continue;
            }
            buscarAlumnoPorNcontrol(nc).ifPresent(al -> sincronizarTutorEnAlumno(padre, al));
        }
    }

    private String keyPadre(PadreFamilia p) {
        return p.getId() != null ? p.getId() : ("tel:" + p.getTelefono());
    }
}
