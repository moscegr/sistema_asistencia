package com.cbtis134.sistema.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuenta de acceso para Padres de Familia / Tutores (autenticación por teléfono de 10 dígitos).
 */
@Document(collection = "padres")
public class PadreFamilia {

    @Id
    private String id;

    @Indexed(unique = true)
    private String telefono;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    private String nombre;
    private boolean activo = true;
    private List<String> hijosNcontrol = new ArrayList<>();
    private String fechaRegistro;
    private String ultimoAcceso;

    public PadreFamilia() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    public List<String> getHijosNcontrol() { return hijosNcontrol; }
    public void setHijosNcontrol(List<String> hijosNcontrol) {
        this.hijosNcontrol = hijosNcontrol != null ? hijosNcontrol : new ArrayList<>();
    }

    public String getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(String fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public String getUltimoAcceso() { return ultimoAcceso; }
    public void setUltimoAcceso(String ultimoAcceso) { this.ultimoAcceso = ultimoAcceso; }
}
