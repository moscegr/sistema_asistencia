package com.cbtis134.sistema;

import com.cbtis134.sistema.controller.CalificacionAdminController;
import com.cbtis134.sistema.model.Alumno;
import com.cbtis134.sistema.model.BoletaSemestral;
import com.cbtis134.sistema.model.BoletaSemestral.MateriaCalificacion;
import com.cbtis134.sistema.model.PadreFamilia;
import com.cbtis134.sistema.repository.AlumnoRepository;
import com.cbtis134.sistema.repository.BoletaSemestralRepository;
import com.cbtis134.sistema.repository.ImportacionSabanaRepository;
import com.cbtis134.sistema.repository.PadreFamiliaRepository;
import com.cbtis134.sistema.service.BoletaPdfService;
import com.cbtis134.sistema.service.PadreFamiliaService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService;
import com.cbtis134.sistema.service.SabanaSiseemsParserService.ResultadoParseo;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PadreYCalificacionesTests {

    @Test
    void testNormalizarTelefono10FormatosMexicanos() {
        assertEquals("7471234567", PadreFamiliaService.normalizarTelefono10("7471234567"));
        assertEquals("7471234567", PadreFamiliaService.normalizarTelefono10("+52 747-123-4567"));
        assertEquals("7471234567", PadreFamiliaService.normalizarTelefono10("5217471234567"));
        assertEquals("7471234567", PadreFamiliaService.normalizarTelefono10("(747) 123 4567"));
        assertNull(PadreFamiliaService.normalizarTelefono10("12345"));
        assertNull(PadreFamiliaService.normalizarTelefono10(""));
        assertNull(PadreFamiliaService.normalizarTelefono10(null));
    }

    @Test
    void testPadreFamiliaNuncaSerializaPassword() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        PadreFamilia p = new PadreFamilia();
        p.setTelefono("7471234567");
        p.setNombre("MARIA LOPEZ");
        p.setPassword("$2a$12$superSecretHash");
        p.setHijosNcontrol(List.of("24312051340234"));

        String json = mapper.writeValueAsString(p);
        assertFalse(json.contains("superSecretHash"));
        assertFalse(json.contains("\"password\""));

        PadreFamilia des = mapper.readValue("{\"telefono\":\"7471234567\",\"password\":\"Clave1234\"}", PadreFamilia.class);
        assertEquals("Clave1234", des.getPassword());
    }

    @Test
    void testSabanaHtmlTable25Columnas() throws Exception {
        String html = """
                <html><head><meta charset="ISO-8859-1"></head><body>
                <table border="1">
                  <tr>
                    <th>CLV_CENTRO</th><th>PLANTEL</th><th>CARRERA</th><th>GENERACION</th><th>TURNO</th>
                    <th>SEMESTRE</th><th>GRUPO</th><th>NO CONTROL</th><th>NOMBRE</th><th>PATERNO</th><th>MATERNO</th>
                    <th>CURP</th><th>NOMBRE ASIGNATURA</th><th>NOMBRE DOCENTE</th><th>RFC DOCENTE</th>
                    <th>PERIODO 1</th><th>PERIODO 2</th><th>PERIODO 3</th><th>CALIFICACION</th>
                    <th>ASISTENCIA PERIODO 1</th><th>ASISTENCIA PERIODO 2</th><th>ASISTENCIA PERIODO 3</th>
                    <th>TIPO ACRED.</th><th>PERIODO</th><th>FIRMADO</th>
                  </tr>
                  <tr>
                    <td>12DCT0001L</td><td>CBTIS NO. 134</td><td>CONSTRUCCIÓN</td><td>2024-2027</td><td>MATUTINO</td>
                    <td>5</td><td>5D</td><td>24312051340234</td><td>JUAN CARLOS</td><td>ADAME</td><td>GARCÍA</td>
                    <td>AAGJ080101HGR01</td><td>APLICACIONES DEL PENSAMIENTO MATEMÁTICO</td><td>DOCENTE PRUEBA</td><td>RFC001</td>
                    <td>8</td><td>5</td><td></td><td></td>
                    <td>21</td><td>15</td><td></td>
                    <td>NA</td><td>SEMESTRAL 1 - 2026</td><td>NO</td>
                  </tr>
                  <tr>
                    <td>12DCT0001L</td><td>CBTIS NO. 134</td><td>CONSTRUCCIÓN</td><td>2024-2027</td><td>MATUTINO</td>
                    <td>5</td><td>5D</td><td>24312051340234</td><td>JUAN CARLOS</td><td>ADAME</td><td>GARCÍA</td>
                    <td>AAGJ080101HGR01</td><td>Formación socioemocional V</td><td>DOCENTE ORIENTA</td><td>RFC002</td>
                    <td>AC</td><td>AC</td><td></td><td></td>
                    <td>7</td><td>5</td><td></td>
                    <td>AC</td><td>SEMESTRAL 1 - 2026</td><td>NO</td>
                  </tr>
                  <tr>
                    <td>12DCT0001L</td><td>CBTIS NO. 134</td><td>CONSTRUCCIÓN</td><td>2024-2027</td><td>MATUTINO</td>
                    <td>5</td><td>5D</td><td>24312051340234</td><td>JUAN CARLOS</td><td>ADAME</td><td>GARCÍA</td>
                    <td>AAGJ080101HGR01</td><td>MÓDULO IV. TOPOGRAFÍA</td><td></td><td></td>
                    <td></td><td></td><td></td><td></td>
                    <td></td><td></td><td></td>
                    <td></td><td>SEMESTRAL 1 - 2026</td><td>NO</td>
                  </tr>
                </table></body></html>
                """;

        SabanaSiseemsParserService parser = new SabanaSiseemsParserService();
        ResultadoParseo res = parser.parsear(
                new ByteArrayInputStream(html.getBytes(Charset.forName("windows-1252"))),
                "detalle_calificaciones.xls",
                null
        );

        assertEquals(3, res.getTotalFilas());
        assertEquals(1, res.getBoletas().size());
        BoletaSemestral b = res.getBoletas().get(0);
        assertEquals("24312051340234", b.getNoControl());
        assertEquals("ADAME GARCÍA JUAN CARLOS", b.getNombreCompleto());
        assertEquals("SEMESTRAL 1 - 2026", b.getPeriodo());
        assertEquals(3, b.getMaterias().size());
        assertEquals(2, b.getTotalMaterias()); // excluye módulo padre
        assertEquals(1, b.getMateriasReprobadas());
        assertEquals(6.5, b.getPromedioGeneral());
        assertEquals("AC", b.getMaterias().get(1).getParcial1());
        assertTrue(b.getMaterias().get(2).isEsModuloPadre());
    }

    @Test
    void testSabanaXlsxPreservaNoControl14Digitos() throws Exception {
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Calificaciones");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Periodo");
            h.createCell(1).setCellValue("Grupo");
            h.createCell(2).setCellValue("No. Control");
            h.createCell(3).setCellValue("Nombre del Alumno");
            h.createCell(4).setCellValue("Materia");
            h.createCell(5).setCellValue("Parcial 1");
            h.createCell(6).setCellValue("Parcial 2");

            Row r = s.createRow(1);
            r.createCell(0).setCellValue("SEMESTRAL 1 - 2026");
            r.createCell(1).setCellValue("1A");
            r.createCell(2).setCellValue("26312051340546");
            r.createCell(3).setCellValue("ADAME GONZALEZ JUAN MANUEL");
            r.createCell(4).setCellValue("Cultura Digital I");
            r.createCell(5).setCellValue(10);
            r.createCell(6).setCellValue(9);
            wb.write(out);
            xlsxBytes = out.toByteArray();
        }

        SabanaSiseemsParserService parser = new SabanaSiseemsParserService();
        ResultadoParseo res = parser.parsear(new ByteArrayInputStream(xlsxBytes), "califs.xlsx", null);
        assertEquals(1, res.getBoletas().size());
        assertEquals("26312051340546", res.getBoletas().get(0).getNoControl());
        assertEquals(9.5, res.getBoletas().get(0).getPromedioGeneral());
    }

    @Test
    void testGenerarBoletaPdfValida() {
        BoletaSemestral b = new BoletaSemestral();
        b.setPlantel("CBTIS NO. 134");
        b.setClvCentro("12DCT0001L");
        b.setCarrera("CONSTRUCCIÓN");
        b.setNoControl("24312051340234");
        b.setNombreCompleto("ADAME GARCÍA JUAN CARLOS");
        b.setSemestre("5");
        b.setTurno("MATUTINO");
        b.setGrupo("5D");
        b.setGeneracion("2024-2027");
        b.setPeriodo("SEMESTRAL 1 - 2026");
        b.setFechaCorte("13/12/2026 14:00");
        b.setPromedioGeneral(7.2);

        MateriaCalificacion m1 = new MateriaCalificacion();
        m1.setClaveMateria("30531-0007-23FE");
        m1.setNombreAsignatura("APLICACIONES DEL PENSAMIENTO MATEMÁTICO");
        m1.setParcial1("8");
        m1.setParcial2("5");
        m1.setAsistencia1("21");
        m1.setAsistencia2("15");

        MateriaCalificacion m2 = new MateriaCalificacion();
        m2.setClaveMateria("30310-0005-23CA");
        m2.setNombreAsignatura("Formación socioemocional V");
        m2.setParcial1("AC");
        m2.setParcial2("AC");
        m2.setAsistencia1("7");
        m2.setAsistencia2("5");

        b.setMaterias(List.of(m1, m2));

        BoletaPdfService pdfService = new BoletaPdfService();
        byte[] pdf = pdfService.generarBoletaPdf(b);
        assertNotNull(pdf);
        assertTrue(pdf.length > 1024, "El PDF debe tener contenido real");
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header);
    }

    @Test
    void testValidacionIdentidadYProteccionIdorPadre() {
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        PadreFamiliaRepository padreRepo = Mockito.mock(PadreFamiliaRepository.class);

        Alumno al = new Alumno();
        al.setNcontrol("24312051340234");
        al.setCurp("AAGJ080101HGR01");
        al.setTeltutor("747-123-4567");
        al.setTutor(Map.of("telefono2", "7479998877"));
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("24312051340234", "24312051340234"))
                .thenReturn(Optional.of(al));

        PadreFamiliaService service = new PadreFamiliaService(padreRepo, alumnoRepo, new BCryptPasswordEncoder(4), null);

        // 1. Coincidencia válida con teléfono principal o secundario
        assertNotNull(service.validarIdentidadHijo("24312051340234", "aagj080101hgr01", "7471234567"));
        assertNotNull(service.validarIdentidadHijo("24312051340234", "AAGJ080101HGR01", "7479998877"));

        // 2. CURP incorrecta -> mensaje genérico
        IllegalArgumentException exCurp = assertThrows(IllegalArgumentException.class,
                () -> service.validarIdentidadHijo("24312051340234", "OTRACURP", "7471234567"));
        assertTrue(exCurp.getMessage().contains("no coinciden"));

        // 3. Teléfono incorrecto -> mensaje genérico
        IllegalArgumentException exTel = assertThrows(IllegalArgumentException.class,
                () -> service.validarIdentidadHijo("24312051340234", "AAGJ080101HGR01", "7470000000"));
        assertTrue(exTel.getMessage().contains("no coinciden"));

        // 4. Protección Anti-IDOR
        PadreFamilia padre = new PadreFamilia();
        padre.setActivo(true);
        padre.setHijosNcontrol(List.of("24312051340234"));
        assertDoesNotThrow(() -> service.verificarPertenenciaHijo(padre, "24312051340234"));
        assertThrows(AccessDeniedException.class, () -> service.verificarPertenenciaHijo(padre, "99999999999999"));
    }

    @Test
    void testRegistroPadreTomaNombreTutorAutomaticamenteDeAlumno() {
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        PadreFamiliaRepository padreRepo = Mockito.mock(PadreFamiliaRepository.class);

        Alumno al = new Alumno();
        al.setNcontrol("24312051340234");
        al.setCurp("AAGJ080101HGR01");
        al.setTeltutor("7471234567");
        al.setNombretutor("ROSA GARCIA MENDOZA");
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("24312051340234", "24312051340234"))
                .thenReturn(Optional.of(al));
        Mockito.when(padreRepo.existsByTelefono("7471234567")).thenReturn(false);
        Mockito.when(padreRepo.save(Mockito.any(PadreFamilia.class))).thenAnswer(inv -> inv.getArgument(0));

        PadreFamiliaService service = new PadreFamiliaService(padreRepo, alumnoRepo, new BCryptPasswordEncoder(4), null);
        PadreFamilia creado = service.registrarPadre("7471234567", "24312051340234", "AAGJ080101HGR01", "MiClaveSegura1", null);
        assertEquals("ROSA GARCIA MENDOZA", creado.getNombre());
        assertEquals(List.of("24312051340234"), creado.getHijosNcontrol());
    }

    @Test
    void testPrevalidacionEmparejamientoPorCurpYCrudCompleto() throws Exception {
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        BoletaSemestralRepository boletaRepo = Mockito.mock(BoletaSemestralRepository.class);
        ImportacionSabanaRepository importRepo = Mockito.mock(ImportacionSabanaRepository.class);

        Alumno al1 = new Alumno();
        al1.setId("al-1");
        al1.setNcontrol("24312051340234");
        al1.setCurp("AAGJ080101HGR01");
        al1.setNombre("JUAN CARLOS");
        al1.setPrimerApellido("ADAME");

        Alumno al2 = new Alumno();
        al2.setId("al-2");
        al2.setNcontrol("24312051349999");
        al2.setCurp("CURPCONINCIDENCIA");
        al2.setNombre("MARIA");
        al2.setPrimerApellido("LOPEZ");

        Mockito.when(alumnoRepo.findAll()).thenReturn(List.of(al1, al2));
        Mockito.when(boletaRepo.findByPeriodo("SEMESTRAL 1 - 2026")).thenReturn(List.of());

        String csv = """
                PERIODO,NO CONTROL,CURP,NOMBRE,NOMBRE ASIGNATURA,PERIODO 1,PERIODO 2
                SEMESTRAL 1 - 2026,24312051340234,AAGJ080101HGR01,ADAME JUAN CARLOS,MATEMATICAS,9,8
                SEMESTRAL 1 - 2026,00000000000001,CURPCONINCIDENCIA,LOPEZ MARIA,INGLES,10,9
                SEMESTRAL 1 - 2026,99999999999999,OTRACURPNOREG,ALUMNO EXTERNO,QUIMICA,7,7
                SEMESTRAL 1 - 2026,,CURPSINCONTROL,FILA INVALIDA,FISICA,8,8
                """;

        CalificacionAdminController ctrl = new CalificacionAdminController(
                new SabanaSiseemsParserService(),
                new BoletaPdfService(),
                boletaRepo,
                importRepo,
                alumnoRepo,
                null
        );

        MockMultipartFile file = new MockMultipartFile("archivo", "sabana.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        ResponseEntity<?> preRes = ctrl.prevalidarSabana(file, null);
        assertEquals(HttpStatus.OK, preRes.getStatusCode());

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) preRes.getBody();
        assertNotNull(body);
        assertEquals(3, body.get("totalBoletasArchivo"));
        assertEquals(1, body.get("filasInvalidas"));
        assertEquals(1, body.get("coincidenPorNcontrol"));
        assertEquals(1, body.get("coincidenPorCurp"));
        assertEquals(1, body.get("sinRegistroEnAlumnos"));
        // Pre-validación nunca debe guardar en MongoDB
        Mockito.verify(boletaRepo, Mockito.never()).saveAll(Mockito.any());

        // Importar con soloVinculados=true debe omitir al alumno externo
        MockMultipartFile file2 = new MockMultipartFile("archivo", "sabana.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        ResponseEntity<?> impRes = ctrl.importarSabana(file2, null, true, true, null);
        assertEquals(HttpStatus.OK, impRes.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> impBody = (Map<String, Object>) impRes.getBody();
        assertEquals(2, impBody.get("totalAlumnos"));
        assertEquals(1, impBody.get("boletasOmitidasSinAlumno"));

        // CRUD: crear boleta, editar boleta y eliminar periodo
        BoletaSemestral nueva = new BoletaSemestral();
        nueva.setNoControl("24312051340234");
        nueva.setPeriodo("SEMESTRAL 1 - 2026");
        nueva.setNombreCompleto("ADAME JUAN CARLOS");
        MateriaCalificacion mat = new MateriaCalificacion();
        mat.setNombreAsignatura("MATEMATICAS");
        mat.setParcial1("9");
        nueva.setMaterias(List.of(mat));

        Mockito.when(boletaRepo.findFirstByNoControlAndPeriodo("24312051340234", "SEMESTRAL 1 - 2026")).thenReturn(Optional.empty());
        Mockito.when(boletaRepo.save(Mockito.any(BoletaSemestral.class))).thenAnswer(inv -> {
            BoletaSemestral saved = inv.getArgument(0);
            saved.setId("bol-1");
            return saved;
        });

        ResponseEntity<?> crearRes = ctrl.crearBoleta(nueva);
        assertEquals(HttpStatus.CREATED, crearRes.getStatusCode());
        BoletaSemestral creada = (BoletaSemestral) crearRes.getBody();
        assertNotNull(creada);
        assertTrue(creada.isVinculadoAlumno());
        assertEquals(9.0, creada.getPromedioGeneral());

        Mockito.when(boletaRepo.findById("bol-1")).thenReturn(Optional.of(creada));
        mat.setParcial2("7");
        ResponseEntity<?> updRes = ctrl.actualizarBoleta("bol-1", creada);
        assertEquals(HttpStatus.OK, updRes.getStatusCode());
        assertEquals(8.0, ((BoletaSemestral) updRes.getBody()).getPromedioGeneral());

        Mockito.when(boletaRepo.findByPeriodo("SEMESTRAL 1 - 2026")).thenReturn(List.of(creada));
        ResponseEntity<?> delPerRes = ctrl.eliminarPorPeriodo("SEMESTRAL 1 - 2026", null, null, null, false);
        assertEquals(HttpStatus.OK, delPerRes.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> delBody = (Map<String, Object>) delPerRes.getBody();
        assertEquals(1, delBody.get("eliminadas"));
    }

    @Test
    void testBuscarAlumnoYAutocompletadoEnNuevaBoleta() {
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        BoletaSemestralRepository boletaRepo = Mockito.mock(BoletaSemestralRepository.class);
        ImportacionSabanaRepository importRepo = Mockito.mock(ImportacionSabanaRepository.class);

        Alumno al = new Alumno();
        al.setId("al-100");
        al.setNcontrol("12344670011122");
        al.setCurp("GARC920529HGRRMR09");
        al.setNombre("KIMBERLY YAMILETH");
        al.setPrimerApellido("GARCIA");
        al.setSegundoApellido("MARTINEZ");
        al.setEspecialidad("INTELIGENCIA ARTIFICIAL");
        al.setGrado("1");
        al.setGrupo("A");
        al.setTurno("Vespertino");

        Mockito.when(alumnoRepo.findAll()).thenReturn(List.of(al));
        Mockito.when(boletaRepo.findFirstByNoControlAndPeriodo("12344670011122", "SEMESTRAL 1 - 2026"))
                .thenReturn(Optional.empty());
        Mockito.when(boletaRepo.save(Mockito.any(BoletaSemestral.class))).thenAnswer(inv -> inv.getArgument(0));

        CalificacionAdminController ctrl = new CalificacionAdminController(
                new SabanaSiseemsParserService(),
                new BoletaPdfService(),
                boletaRepo,
                importRepo,
                alumnoRepo,
                null
        );

        ResponseEntity<?> buscaRes = ctrl.buscarAlumnoParaBoleta("12344670011122");
        assertEquals(HttpStatus.OK, buscaRes.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> info = (Map<String, Object>) buscaRes.getBody();
        assertNotNull(info);
        assertEquals(true, info.get("encontrado"));
        assertEquals("GARCIA MARTINEZ KIMBERLY YAMILETH", info.get("nombreCompleto"));
        assertEquals("INTELIGENCIA ARTIFICIAL", info.get("carrera"));
        assertEquals("VESPERTINO", info.get("turno"));

        // Al crear boleta enviando solo noControl + periodo + materia, el backend autocompleta todo lo demás
        BoletaSemestral boletaMinima = new BoletaSemestral();
        boletaMinima.setNoControl("12344670011122");
        boletaMinima.setPeriodo("SEMESTRAL 1 - 2026");
        MateriaCalificacion m = new MateriaCalificacion();
        m.setNombreAsignatura("CULTURA DIGITAL I");
        m.setParcial1("10");
        boletaMinima.setMaterias(List.of(m));

        ResponseEntity<?> crearRes = ctrl.crearBoleta(boletaMinima);
        assertEquals(HttpStatus.CREATED, crearRes.getStatusCode());
        BoletaSemestral creada = (BoletaSemestral) crearRes.getBody();
        assertNotNull(creada);
        assertEquals("GARCIA MARTINEZ KIMBERLY YAMILETH", creada.getNombreCompleto());
        assertEquals("GARC920529HGRRMR09", creada.getCurp());
        assertEquals("INTELIGENCIA ARTIFICIAL", creada.getCarrera());
        assertEquals("1", creada.getSemestre());
        assertEquals("A", creada.getGrupo());
        assertEquals("VESPERTINO", creada.getTurno());
    }

    @Test
    void testBoletaPdfUsaConfiguracionDirectorFirmaYFormatoOficial() {
        assertEquals("1", BoletaPdfService.normalizarSemestreNumero("PRIMER SEMESTRE"));
        assertEquals("5", BoletaPdfService.normalizarSemestreNumero("5"));
        assertEquals("1A", BoletaPdfService.formatearGrupo("1", "A"));
        assertEquals("5D", BoletaPdfService.formatearGrupo("5", "5D"));
        assertEquals("2024-2027", BoletaPdfService.resolverGeneracion(null, "24312051340234"));

        String png1x1 = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
        org.bson.Document cfgMock = new org.bson.Document("_id", "sistema")
                .append("nombre_plantel", "CBTIS NO. 134")
                .append("cct_escuela", "12DCT0001L")
                .append("nombre_director", "DIRECTOR CONFIGURADO TEST")
                .append("firma_director_base64", png1x1);

        BoletaPdfService pdfService = new BoletaPdfService() {
            @Override
            protected org.bson.Document obtenerDocumentoConfigSistema() {
                return cfgMock;
            }
        };

        BoletaSemestral b = new BoletaSemestral();
        b.setCarrera("INTELIGENCIA ARTIFICIAL");
        b.setNoControl("24312051340234");
        b.setNombreCompleto("GARCIA MARTINEZ KIMBERLY YAMILETH");
        b.setSemestre("PRIMER SEMESTRE");
        b.setGrupo("A");
        b.setTurno("VESPERTINO");
        b.setPeriodo("SEMESTRAL 1 - 2026");

        MateriaCalificacion mat = new MateriaCalificacion();
        mat.setClaveMateria("30531-0007-23FE");
        mat.setNombreAsignatura("CULTURA DIGITAL I");
        mat.setNombreDocente("CRUZ ENRIQUE GARCIA");
        mat.setParcial1("10");
        mat.setParcial2("9");
        mat.setAsistencia1("25");
        mat.setAsistencia2("15");
        b.setMaterias(List.of(mat));

        byte[] pdf = pdfService.generarBoletaPdf(b);
        assertNotNull(pdf);
        assertTrue(pdf.length > 1024);
        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
    }

    @Test
    void testPadreAdminControllerCrudCompleto() {
        PadreFamiliaRepository padreRepo = Mockito.mock(PadreFamiliaRepository.class);
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

        PadreFamiliaService padreService = new PadreFamiliaService(padreRepo, alumnoRepo, passwordEncoder, null);
        com.cbtis134.sistema.controller.PadreAdminController controller =
                new com.cbtis134.sistema.controller.PadreAdminController(padreRepo, padreService, passwordEncoder);

        Alumno al = new Alumno();
        al.setNcontrol("23312051340099");
        al.setNombre("LUCIA");
        al.setApepat("GOMEZ");
        al.setApemat("RUIZ");
        al.setNombretutor("CARLOS GOMEZ");
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("23312051340099", "23312051340099"))
                .thenReturn(Optional.of(al));
        Mockito.when(padreRepo.existsByTelefono("7471112233")).thenReturn(false);
        Mockito.when(padreRepo.save(Mockito.any(PadreFamilia.class))).thenAnswer(inv -> {
            PadreFamilia p = inv.getArgument(0);
            if (p.getId() == null) p.setId("p-1");
            return p;
        });

        // Teléfono inválido (menos de 10 dígitos -> normalizarTelefono10 retorna null)
        var resTelInvalido = controller.crear(Map.of(
                "telefono", "12345",
                "nombre", "CARLOS",
                "password", "ClaveAdmin123"
        ));
        assertEquals(400, resTelInvalido.getStatusCode().value());

        var resCrear = controller.crear(Map.of(
                "telefono", "7471112233",
                "ncontrol", "23312051340099",
                "password", "ClaveAdmin123",
                "activo", true
        ));
        assertEquals(200, resCrear.getStatusCode().value());
        PadreFamilia creado = (PadreFamilia) resCrear.getBody();
        assertNotNull(creado);
        assertEquals("7471112233", creado.getTelefono());
        assertEquals("CARLOS GOMEZ", creado.getNombre());
        assertEquals(List.of("23312051340099"), creado.getHijosNcontrol());
        assertTrue(passwordEncoder.matches("ClaveAdmin123", creado.getPassword()));

        Mockito.when(padreRepo.existsByTelefono("7471112233")).thenReturn(true);
        var resDuplicado = controller.crear(Map.of(
                "telefono", "7471112233",
                "nombre", "OTRO",
                "password", "ClaveAdmin123"
        ));
        assertEquals(400, resDuplicado.getStatusCode().value());

        PadreFamilia otroPadre = new PadreFamilia();
        otroPadre.setId("p-2");
        otroPadre.setTelefono("7479998877");
        Mockito.when(padreRepo.findById("p-1")).thenReturn(Optional.of(creado));
        Mockito.when(padreRepo.findByTelefono("7479998877")).thenReturn(Optional.of(otroPadre));
        var resConflictoTel = controller.actualizar("p-1", Map.of(
                "telefono", "7479998877",
                "nombre", "CARLOS GOMEZ",
                "activo", true
        ));
        assertEquals(400, resConflictoTel.getStatusCode().value());

        Mockito.when(padreRepo.findByTelefono("7475556677")).thenReturn(Optional.empty());
        var resEdit = controller.actualizar("p-1", Map.of(
                "telefono", "7475556677",
                "nombre", "CARLOS GOMEZ ACTUALIZADO",
                "activo", false,
                "passwordNueva", "NuevaClave99"
        ));
        assertEquals(200, resEdit.getStatusCode().value());
        PadreFamilia actualizado = (PadreFamilia) resEdit.getBody();
        assertNotNull(actualizado);
        assertEquals("7475556677", actualizado.getTelefono());
        assertEquals("CARLOS GOMEZ ACTUALIZADO", actualizado.getNombre());
        assertFalse(actualizado.isActivo());
        assertTrue(passwordEncoder.matches("NuevaClave99", actualizado.getPassword()));

        Mockito.when(padreRepo.existsById("p-1")).thenReturn(true);
        var resDel = controller.eliminar("p-1");
        assertEquals(200, resDel.getStatusCode().value());
        Mockito.verify(padreRepo).deleteById("p-1");

        Mockito.when(padreRepo.existsById("no-existe")).thenReturn(false);
        assertEquals(404, controller.eliminar("no-existe").getStatusCode().value());
    }

    @Test
    void testSincronizacionBidireccionalTutorYAlumnoYDetalleHijos() {
        PadreFamiliaRepository padreRepo = Mockito.mock(PadreFamiliaRepository.class);
        AlumnoRepository alumnoRepo = Mockito.mock(AlumnoRepository.class);
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

        PadreFamiliaService padreService = new PadreFamiliaService(padreRepo, alumnoRepo, passwordEncoder, null);
        com.cbtis134.sistema.controller.PadreAdminController controller =
                new com.cbtis134.sistema.controller.PadreAdminController(padreRepo, padreService, passwordEncoder);

        Alumno al1 = new Alumno();
        al1.setNcontrol("23312051340010");
        al1.setNombre("SOFIA");
        al1.setApepat("MENDOZA");
        al1.setApemat("LUNA");
        al1.setEspecialidad("PROGRAMACION");
        al1.setGrado("3");
        al1.setGrupo("A");
        al1.setTurno("MATUTINO");
        al1.setNombretutor("TUTOR ANTERIOR");
        al1.setTeltutor("7470000001");
        al1.setTutor(new java.util.HashMap<>(Map.of("nombre", "TUTOR ANTERIOR", "telefono", "7470000001")));

        Alumno al2 = new Alumno();
        al2.setNcontrol("23312051340011");
        al2.setNombre("DIEGO");
        al2.setApepat("MENDOZA");
        al2.setApemat("LUNA");
        al2.setNombretutor("ROBERTO MENDOZA");
        al2.setTeltutor("7471110000");

        PadreFamilia padre = new PadreFamilia();
        padre.setId("p-sync-1");
        padre.setTelefono("7471110000");
        padre.setNombre("ROBERTO MENDOZA");
        padre.setActivo(true);
        padre.setHijosNcontrol(new java.util.ArrayList<>(List.of("23312051340010", "23312051340011")));

        Mockito.when(padreRepo.findById("p-sync-1")).thenReturn(Optional.of(padre));
        Mockito.when(padreRepo.findByTelefono("7472223344")).thenReturn(Optional.empty());
        Mockito.when(padreRepo.save(Mockito.any(PadreFamilia.class))).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("23312051340010", "23312051340010"))
                .thenReturn(Optional.of(al1));
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("23312051340011", "23312051340011"))
                .thenReturn(Optional.of(al2));
        Mockito.when(alumnoRepo.save(Mockito.any(Alumno.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Actualizar tutor -> sincroniza todos sus alumnos vinculados
        var resEdit = controller.actualizar("p-sync-1", Map.of(
                "telefono", "7472223344",
                "nombre", "ROBERTO MENDOZA NUEVO",
                "activo", true
        ));
        assertEquals(200, resEdit.getStatusCode().value());
        assertEquals("ROBERTO MENDOZA NUEVO", al1.getNombretutor());
        assertEquals("7472223344", al1.getTeltutor());
        assertEquals("7472223344", al1.getTutor().get("telefono"));
        assertEquals("ROBERTO MENDOZA NUEVO", al2.getNombretutor());
        assertEquals("7472223344", al2.getTeltutor());

        // 2. Vincular nuevo alumno manualmente -> cambia los datos del tutor dentro de Alumno
        Alumno al3 = new Alumno();
        al3.setNcontrol("23312051340012");
        al3.setNombre("VALERIA");
        al3.setApepat("TORRES");
        al3.setNombretutor("OTRO TUTOR");
        al3.setTeltutor("7479990000");
        Mockito.when(alumnoRepo.findFirstByNcontrolOrMatricula("23312051340012", "23312051340012"))
                .thenReturn(Optional.of(al3));
        Mockito.when(padreRepo.findByTelefono("7479990000")).thenReturn(Optional.empty());

        var resVinc = controller.vincularManual("p-sync-1", Map.of("ncontrol", "23312051340012"));
        assertEquals(200, resVinc.getStatusCode().value());
        assertEquals("ROBERTO MENDOZA NUEVO", al3.getNombretutor());
        assertEquals("7472223344", al3.getTeltutor());

        // 3. listarHijos devuelve detalle completo de hijos vinculados
        var resHijos = controller.listarHijos("p-sync-1");
        assertEquals(200, resHijos.getStatusCode().value());
        @SuppressWarnings("unchecked")
        Map<String, Object> bodyHijos = (Map<String, Object>) resHijos.getBody();
        assertNotNull(bodyHijos);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> listaHijos = (List<Map<String, Object>>) bodyHijos.get("hijos");
        assertEquals(3, listaHijos.size());
        assertEquals("SOFIA MENDOZA LUNA", listaHijos.get(0).get("nombreCompleto"));
        assertEquals("PROGRAMACION", listaHijos.get(0).get("especialidad"));

        // 4. Actualizar Alumno -> sincroniza hacia PadreFamilia y hermanos
        al1.setNombretutor("ROBERTO MENDOZA DESDE ALUMNO");
        al1.setTeltutor("7478887766");
        Mockito.when(padreRepo.findByHijosNcontrolContaining("23312051340010")).thenReturn(List.of(padre));
        Mockito.when(padreRepo.findByTelefono("7478887766")).thenReturn(Optional.empty());

        padreService.sincronizarAlumnoHaciaTutor(al1, "7472223344");
        assertEquals("7478887766", padre.getTelefono());
        assertEquals("ROBERTO MENDOZA DESDE ALUMNO", padre.getNombre());
        assertEquals("7478887766", al2.getTeltutor());
        assertEquals("ROBERTO MENDOZA DESDE ALUMNO", al2.getNombretutor());

        // 5. Si al editar Alumno se ingresa el teléfono de otro PadreFamilia ya existente, se reasigna sin colisión
        PadreFamilia otroTutor = new PadreFamilia();
        otroTutor.setId("p-otro");
        otroTutor.setTelefono("7475554433");
        otroTutor.setNombre("MARIA LOPEZ");
        otroTutor.setHijosNcontrol(new java.util.ArrayList<>());
        al1.setTeltutor("7475554433");
        al1.setNombretutor("MARIA LOPEZ");
        Mockito.when(padreRepo.findByTelefono("7475554433")).thenReturn(Optional.of(otroTutor));

        padreService.sincronizarAlumnoHaciaTutor(al1, "7478887766");
        assertFalse(padre.getHijosNcontrol().contains("23312051340010"));
        assertTrue(otroTutor.getHijosNcontrol().contains("23312051340010"));

        // 6. listar() enriquece hijosDetalle con nombre completo, grado y grupo, y filtra por nombre del hijo
        Mockito.when(padreRepo.findAll()).thenReturn(List.of(padre));
        padre.setHijosNcontrol(new java.util.ArrayList<>(List.of("23312051340010")));
        List<Map<String, Object>> listadoPorHijo = controller.listar("SOFIA MENDOZA");
        assertEquals(1, listadoPorHijo.size());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> detalle = (List<Map<String, Object>>) listadoPorHijo.get(0).get("hijosDetalle");
        assertNotNull(detalle);
        assertEquals("SOFIA MENDOZA LUNA", detalle.get(0).get("nombreCompleto"));
        assertEquals("3", detalle.get(0).get("grado"));
        assertEquals("A", detalle.get(0).get("grupo"));
    }

    @Test
    void testBoletaPdfColumnaMateriasYParidadYParserClaveAsignatura() throws Exception {
        // 1. Parser reconoce CLAVE_ASIGNATURA
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Calificaciones");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("PERIODO");
            h.createCell(1).setCellValue("NO_CONTROL");
            h.createCell(2).setCellValue("CLAVE_ASIGNATURA");
            h.createCell(3).setCellValue("NOMBRE_ASIGNATURA");
            h.createCell(4).setCellValue("PERIODO_1");

            Row r = s.createRow(1);
            r.createCell(0).setCellValue("SEMESTRAL 1 - 2026");
            r.createCell(1).setCellValue("26312051340551");
            r.createCell(2).setCellValue("30531-0007-23FE");
            r.createCell(3).setCellValue("CULTURA DIGITAL I");
            r.createCell(4).setCellValue(9);
            wb.write(out);
            xlsxBytes = out.toByteArray();
        }
        SabanaSiseemsParserService parser = new SabanaSiseemsParserService();
        ResultadoParseo parsed = parser.parsear(new ByteArrayInputStream(xlsxBytes), "con_clave.xlsx", null);
        assertEquals("30531-0007-23FE", parsed.getBoletas().get(0).getMaterias().get(0).getClaveMateria());

        // 2. Boleta sin claves (formato estándar de sábana SISEEMS): usa columna NO. con numeración 1, 2 y respaldo de Alumno
        BoletaSemestral sinClave = new BoletaSemestral();
        sinClave.setNoControl("26312051340551");
        sinClave.setPeriodo("SEMESTRAL 1 - 2026");
        sinClave.setFechaCorte("13/12/2026 22:41");
        MateriaCalificacion m1 = new MateriaCalificacion();
        m1.setNombreAsignatura("Ciencias Sociales I");
        m1.setParcial1("8");
        MateriaCalificacion m2 = new MateriaCalificacion();
        m2.setNombreAsignatura("Formacion socioemocional I");
        m2.setParcial1("NAC");
        sinClave.setMaterias(List.of(m1, m2));

        Alumno al = new Alumno();
        al.setNcontrol("26312051340551");
        al.setNombre("NICOLAS");
        al.setApepat("BAYLON");
        al.setApemat("SANDOVAL");
        al.setEspecialidad("COMPONENTE BASICO");
        al.setGrado("1");
        al.setGrupo("A");
        al.setTurno("VESPERTINO");

        BoletaPdfService pdfService = new BoletaPdfService();
        byte[] pdfSinClave = pdfService.generarBoletaPdf(sinClave, al);
        assertEquals("%PDF-", new String(pdfSinClave, 0, 5, StandardCharsets.US_ASCII));
        try (com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(pdfSinClave)) {
            String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader).getTextFromPage(1);
            assertTrue(texto.contains("NO."));
            assertTrue(texto.contains("BAYLON SANDOVAL NICOLAS"));
            assertTrue(texto.contains("Ciencias Sociales I"));
        }

        // 3. Boleta con claves: muestra encabezado MATERIAS y la clave registrada
        m1.setClaveMateria("30531-0007-23FE");
        byte[] pdfConClave = pdfService.generarBoletaPdf(sinClave, al);
        try (com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(pdfConClave)) {
            String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader).getTextFromPage(1);
            assertTrue(texto.contains("MATERIAS"));
            assertTrue(texto.contains("30531-0007-23FE"));
        }

        // 4. Carta Vertical (height > width) y 1 sola página incluso con 8 materias
        BoletaSemestral ochoMaterias = new BoletaSemestral();
        ochoMaterias.setNoControl("26312051340551");
        ochoMaterias.setPeriodo("SEMESTRAL 1 - 2026");
        ochoMaterias.setCarrera("COMPONENTE BASICO Y PROPEDEUTICO");
        ochoMaterias.setGrupo("1A");
        ochoMaterias.setSemestre("1");
        ochoMaterias.setTurno("VESPERTINO");
        ochoMaterias.setNombreCompleto("BAYLON SANDOVAL NICOLAS");
        List<MateriaCalificacion> lista8 = new java.util.ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            MateriaCalificacion item = new MateriaCalificacion();
            item.setNombreAsignatura("ASIGNATURA DE PRUEBA " + i + " CON NOMBRE LARGO DE PLAN DE ESTUDIOS");
            item.setParcial1("8");
            item.setParcial2("9");
            item.setAsistencia1("24");
            item.setAsistencia2("20");
            item.setCalificacionFinal("9");
            lista8.add(item);
        }
        ochoMaterias.setMaterias(lista8);
        byte[] pdf8 = pdfService.generarBoletaPdf(ochoMaterias, al);
        try (com.lowagie.text.pdf.PdfReader reader8 = new com.lowagie.text.pdf.PdfReader(pdf8)) {
            assertEquals(1, reader8.getNumberOfPages());
            com.lowagie.text.Rectangle rect = reader8.getPageSize(1);
            assertTrue(rect.getHeight() > rect.getWidth(), "La boleta debe generarse en hoja Carta Vertical");
            assertEquals(612f, rect.getWidth(), 1f);
            assertEquals(792f, rect.getHeight(), 1f);
        }
    }
}
