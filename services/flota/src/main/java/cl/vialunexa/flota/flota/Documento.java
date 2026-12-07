package cl.vialunexa.flota.flota;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Licencia de conducir (conductor) o permiso de circulación (vehículo) y su revisión */
@Entity
@Table(name = "documento")
public class Documento {

    public static final String LICENCIA = "licencia_conducir";
    public static final String PERMISO = "permiso_circulacion";
    public static final String PENDIENTE = "Pendiente";
    public static final String APROBADO = "Aprobado";
    public static final String RECHAZADO = "Rechazado";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String tipo;

    @Column(name = "conductor_id")
    private Long conductorId;

    @Column(name = "vehiculo_id")
    private Long vehiculoId;

    @Column(name = "archivo_ref")
    private String archivoRef;

    @Column(name = "nombre_archivo")
    private String nombreArchivo;

    @Column(name = "mime_type")
    private String mimeType;

    @CreationTimestamp
    @Column(name = "subido_en", updatable = false)
    private LocalDateTime subidoEn;

    private String estado = PENDIENTE;

    @Column(name = "nota_revision")
    private String notaRevision;

    @Column(name = "revisado_por")
    private Long revisadoPor;

    @Column(name = "revisado_en")
    private LocalDateTime revisadoEn;

    protected Documento() {
    }

    public static Documento licencia(long conductorId, String ref, String nombre, String mime) {
        Documento d = new Documento();
        d.tipo = LICENCIA;
        d.conductorId = conductorId;
        d.archivoRef = ref;
        d.nombreArchivo = nombre;
        d.mimeType = mime;
        return d;
    }

    public static Documento permiso(long vehiculoId, String ref, String nombre, String mime) {
        Documento d = new Documento();
        d.tipo = PERMISO;
        d.vehiculoId = vehiculoId;
        d.archivoRef = ref;
        d.nombreArchivo = nombre;
        d.mimeType = mime;
        return d;
    }

    public void revisar(boolean aprobado, String nota, long adminId) {
        this.estado = aprobado ? APROBADO : RECHAZADO;
        this.notaRevision = aprobado ? null : nota;
        this.revisadoPor = adminId;
        this.revisadoEn = LocalDateTime.now();
    }

    /** Vuelve a revisión (p. ej. cambió la clase de licencia o la patente) */
    public void volverARevision() {
        this.estado = PENDIENTE;
        this.notaRevision = null;
        this.revisadoPor = null;
        this.revisadoEn = null;
    }

    public Long getId() { return id; }
    public String getTipo() { return tipo; }
    public Long getConductorId() { return conductorId; }
    public Long getVehiculoId() { return vehiculoId; }
    public String getArchivoRef() { return archivoRef; }
    public String getNombreArchivo() { return nombreArchivo; }
    public String getMimeType() { return mimeType; }
    public LocalDateTime getSubidoEn() { return subidoEn; }
    public String getEstado() { return estado; }
    public String getNotaRevision() { return notaRevision; }
}
