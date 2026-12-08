package cl.vialunexa.catalogo.catalogo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.type.NumericBooleanConverter;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tarifa")
public class Tarifa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String modalidad;
    @Column(name = "tarifa_base")
    private int tarifaBase;
    @Column(name = "valor_km")
    private int valorKm;
    @Column(name = "valor_hora_espera")
    private int valorHoraEspera;
    @CreationTimestamp
    @Column(name = "vigente_desde", updatable = false)
    private LocalDateTime vigenteDesde;
    @Column(name = "creado_por")
    private Long creadoPor;

    protected Tarifa() {
    }

    public Tarifa(String modalidad, int tarifaBase, int valorKm, int valorHoraEspera, Long creadoPor) {
        this.modalidad = modalidad;
        this.tarifaBase = tarifaBase;
        this.valorKm = valorKm;
        this.valorHoraEspera = valorHoraEspera;
        this.creadoPor = creadoPor;
    }

    public Long getId() { return id; }
    public String getModalidad() { return modalidad; }
    public int getTarifaBase() { return tarifaBase; }
    public int getValorKm() { return valorKm; }
    public int getValorHoraEspera() { return valorHoraEspera; }
    public LocalDateTime getVigenteDesde() { return vigenteDesde; }
}
