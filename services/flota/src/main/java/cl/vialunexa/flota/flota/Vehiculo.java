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
@Table(name = "vehiculo")
public class Vehiculo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** null = vehículo de la empresa */
    @Column(name = "conductor_id")
    private Long conductorId;

    @Column(name = "marca_modelo")
    private String marcaModelo;

    @Column(unique = true)
    private String patente;

    private int anio;
    private int capacidad;
    private String descripcion;

    @Convert(converter = NumericBooleanConverter.class)
    private Boolean activo = true;

    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    private LocalDateTime creadoEn;

    protected Vehiculo() {
    }

    public Vehiculo(Long conductorId) {
        this.conductorId = conductorId;
    }

    public void actualizar(String marcaModelo, String patente, int anio, int capacidad, String descripcion) {
        this.marcaModelo = marcaModelo;
        this.patente = patente;
        this.anio = anio;
        this.capacidad = capacidad;
        this.descripcion = descripcion;
    }

    public Long getId() { return id; }
    public Long getConductorId() { return conductorId; }
    public String getMarcaModelo() { return marcaModelo; }
    public String getPatente() { return patente; }
    public int getAnio() { return anio; }
    public int getCapacidad() { return capacidad; }
    public String getDescripcion() { return descripcion; }
    public boolean isActivo() { return Boolean.TRUE.equals(activo); }
}
