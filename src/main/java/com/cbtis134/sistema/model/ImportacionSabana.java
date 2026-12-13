package com.cbtis134.sistema.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Registro de auditoría para cada carga de sábana de calificaciones de SISEEMS.
 */
@Document(collection = "importaciones_sabana")
public class ImportacionSabana {

    @Id
    private String id;
    private String nombreArchivo;
    private String periodo;
    private String subidoPor;
    private String fechaImportacion;
    private int totalFilas;
    private int totalAlumnos;
    private int totalMaterias;
    private int alumnosVinculadosEnSistema;
    private int alumnosSinRegistroEnSistema;

    public ImportacionSabana() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getNombreArchivo() { return nombreArchivo; }
    public void setNombreArchivo(String nombreArchivo) { this.nombreArchivo = nombreArchivo; }

    public String getPeriodo() { return periodo; }
    public void setPeriodo(String periodo) { this.periodo = periodo; }

    public String getSubidoPor() { return subidoPor; }
    public void setSubidoPor(String subidoPor) { this.subidoPor = subidoPor; }

    public String getFechaImportacion() { return fechaImportacion; }
    public void setFechaImportacion(String fechaImportacion) { this.fechaImportacion = fechaImportacion; }

    public int getTotalFilas() { return totalFilas; }
    public void setTotalFilas(int totalFilas) { this.totalFilas = totalFilas; }

    public int getTotalAlumnos() { return totalAlumnos; }
    public void setTotalAlumnos(int totalAlumnos) { this.totalAlumnos = totalAlumnos; }

    public int getTotalMaterias() { return totalMaterias; }
    public void setTotalMaterias(int totalMaterias) { this.totalMaterias = totalMaterias; }

    public int getAlumnosVinculadosEnSistema() { return alumnosVinculadosEnSistema; }
    public void setAlumnosVinculadosEnSistema(int alumnosVinculadosEnSistema) { this.alumnosVinculadosEnSistema = alumnosVinculadosEnSistema; }

    public int getAlumnosSinRegistroEnSistema() { return alumnosSinRegistroEnSistema; }
    public void setAlumnosSinRegistroEnSistema(int alumnosSinRegistroEnSistema) { this.alumnosSinRegistroEnSistema = alumnosSinRegistroEnSistema; }
}
