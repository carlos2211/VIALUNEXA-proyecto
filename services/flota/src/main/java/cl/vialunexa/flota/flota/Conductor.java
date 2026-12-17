package cl.vialunexa.flota.flota;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.type.NumericBooleanConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "conductor")
public class Conductor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Cuenta del conductor en usuarios-service (null si lo registró el administrador) */
    @Column(name = "usuario_id", unique = true)
    private Long usuarioId;

    private String nombre;
    private String telefono;

    @Column(name = "clase_licencia")
    private String claseLicencia;

    private String descripcion;

    @Column(name = "foto_ref")
    private String fotoRef;

    @Convert(converter = NumericBooleanConverter.class)
    private Boolean activo = true;

    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    private LocalDateTime creadoEn;

    protected Conductor() {
    }

    public Conductor(Long usuarioId) {
        this.usuarioId = usuarioId;
    }

    public void actualizar(String nombre, String telefono, String claseLicencia, String descripcion) {
        this.nombre = nombre;
        this.telefono = telefono;
        this.claseLicencia = claseLicencia;
        this.descripcion = descripcion;
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public String getNombre() { return nombre; }
    public String getTelefono() { return telefono; }
    public String getClaseLicencia() { return claseLicencia; }
    public String getDescripcion() { return descripcion; }
    public boolean isActivo() { return Boolean.TRUE.equals(activo); }

    /** El administrador lo desactiva (no se puede asignar) o lo vuelve a activar */
    public void setActivo(boolean activo) { this.activo = activo; }
    public String getFotoRef() { return fotoRef; }
    public void setFotoRef(String fotoRef) { this.fotoRef = fotoRef; }
}
