package com.cbtis134.sistema.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

/**
 * Representa la boleta de calificaciones semestral de un alumno importada desde SISEEMS.
 */
@Document(collection = "boletas_siseems")
@CompoundIndex(name = "idx_ncontrol_periodo", def = "{'noControl': 1, 'periodo': 1}", unique = true)
public class BoletaSemestral {

    @Id
    private String id;

    @Indexed
    private String noControl;
    private String curp;
    private String nombreCompleto;
    private String clvCentro;
    private String plantel;
    private String subsistema;
    private String carrera;
    private String modalidad = "BT";
    private String generacion;
    private String turno;
    private String semestre;
    private String grupo;

    @Indexed
    private String periodo;
    private String idCiclo;
    private String fechaCorte;

    private List<MateriaCalificacion> materias = new ArrayList<>();
    private Double promedioGeneral;
    private int materiasReprobadas;
    private int totalMaterias;

    private String alumnoId;
    private boolean vinculadoAlumno;
    private String tipoCoincidencia;
    private String noControlSiseems;

    public BoletaSemestral() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getNoControl() { return noControl; }
    public void setNoControl(String noControl) { this.noControl = noControl; }

    public String getCurp() { return curp; }
    public void setCurp(String curp) { this.curp = curp; }

    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }

    public String getClvCentro() { return clvCentro; }
    public void setClvCentro(String clvCentro) { this.clvCentro = clvCentro; }

    public String getPlantel() { return plantel; }
    public void setPlantel(String plantel) { this.plantel = plantel; }

    public String getSubsistema() { return subsistema; }
    public void setSubsistema(String subsistema) { this.subsistema = subsistema; }

    public String getCarrera() { return carrera; }
    public void setCarrera(String carrera) { this.carrera = carrera; }

    public String getModalidad() { return modalidad; }
    public void setModalidad(String modalidad) { this.modalidad = modalidad; }

    public String getGeneracion() { return generacion; }
    public void setGeneracion(String generacion) { this.generacion = generacion; }

    public String getTurno() { return turno; }
    public void setTurno(String turno) { this.turno = turno; }

    public String getSemestre() { return semestre; }
    public void setSemestre(String semestre) { this.semestre = semestre; }

    public String getGrupo() { return grupo; }
    public void setGrupo(String grupo) { this.grupo = grupo; }

    public String getPeriodo() { return periodo; }
    public void setPeriodo(String periodo) { this.periodo = periodo; }

    public String getIdCiclo() { return idCiclo; }
    public void setIdCiclo(String idCiclo) { this.idCiclo = idCiclo; }

    public String getFechaCorte() { return fechaCorte; }
    public void setFechaCorte(String fechaCorte) { this.fechaCorte = fechaCorte; }

    public List<MateriaCalificacion> getMaterias() { return materias; }
    public void setMaterias(List<MateriaCalificacion> materias) {
        this.materias = materias != null ? materias : new ArrayList<>();
    }

    public Double getPromedioGeneral() { return promedioGeneral; }
    public void setPromedioGeneral(Double promedioGeneral) { this.promedioGeneral = promedioGeneral; }

    public int getMateriasReprobadas() { return materiasReprobadas; }
    public void setMateriasReprobadas(int materiasReprobadas) { this.materiasReprobadas = materiasReprobadas; }

    public int getTotalMaterias() { return totalMaterias; }
    public void setTotalMaterias(int totalMaterias) { this.totalMaterias = totalMaterias; }

    public String getAlumnoId() { return alumnoId; }
    public void setAlumnoId(String alumnoId) { this.alumnoId = alumnoId; }

    public boolean isVinculadoAlumno() { return vinculadoAlumno; }
    public void setVinculadoAlumno(boolean vinculadoAlumno) { this.vinculadoAlumno = vinculadoAlumno; }

    public String getTipoCoincidencia() { return tipoCoincidencia; }
    public void setTipoCoincidencia(String tipoCoincidencia) { this.tipoCoincidencia = tipoCoincidencia; }

    public String getNoControlSiseems() { return noControlSiseems; }
    public void setNoControlSiseems(String noControlSiseems) { this.noControlSiseems = noControlSiseems; }

    public static class MateriaCalificacion {
        private String claveMateria;
        private String nombreAsignatura;
        private boolean esModuloPadre;
        private String nombreDocente;
        private String rfcDocente;
        private String parcial1;
        private String parcial2;
        private String parcial3;
        private String calificacionFinal;
        private String asistencia1;
        private String asistencia2;
        private String asistencia3;
        private String tipoAcreditacion;
        private Boolean firmado;

        public MateriaCalificacion() {}

        public String getClaveMateria() { return claveMateria; }
        public void setClaveMateria(String claveMateria) { this.claveMateria = claveMateria; }

        public String getNombreAsignatura() { return nombreAsignatura; }
        public void setNombreAsignatura(String nombreAsignatura) { this.nombreAsignatura = nombreAsignatura; }

        public boolean isEsModuloPadre() { return esModuloPadre; }
        public void setEsModuloPadre(boolean esModuloPadre) { this.esModuloPadre = esModuloPadre; }

        public String getNombreDocente() { return nombreDocente; }
        public void setNombreDocente(String nombreDocente) { this.nombreDocente = nombreDocente; }

        public String getRfcDocente() { return rfcDocente; }
        public void setRfcDocente(String rfcDocente) { this.rfcDocente = rfcDocente; }

        public String getParcial1() { return parcial1; }
        public void setParcial1(String parcial1) { this.parcial1 = parcial1; }

        public String getParcial2() { return parcial2; }
        public void setParcial2(String parcial2) { this.parcial2 = parcial2; }

        public String getParcial3() { return parcial3; }
        public void setParcial3(String parcial3) { this.parcial3 = parcial3; }

        public String getCalificacionFinal() { return calificacionFinal; }
        public void setCalificacionFinal(String calificacionFinal) { this.calificacionFinal = calificacionFinal; }

        public String getAsistencia1() { return asistencia1; }
        public void setAsistencia1(String asistencia1) { this.asistencia1 = asistencia1; }

        public String getAsistencia2() { return asistencia2; }
        public void setAsistencia2(String asistencia2) { this.asistencia2 = asistencia2; }

        public String getAsistencia3() { return asistencia3; }
        public void setAsistencia3(String asistencia3) { this.asistencia3 = asistencia3; }

        public String getTipoAcreditacion() { return tipoAcreditacion; }
        public void setTipoAcreditacion(String tipoAcreditacion) { this.tipoAcreditacion = tipoAcreditacion; }

        public Boolean getFirmado() { return firmado; }
        public void setFirmado(Boolean firmado) { this.firmado = firmado; }
    }
}
