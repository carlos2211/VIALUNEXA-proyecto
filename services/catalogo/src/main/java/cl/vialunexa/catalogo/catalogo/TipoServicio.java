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
@Table(name = "tipo_servicio")
public class TipoServicio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nombre;
    private String icono;
    @Convert(converter = NumericBooleanConverter.class)
    private Boolean activo = true;

    protected TipoServicio() {
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getIcono() { return icono; }
    public boolean isActivo() { return Boolean.TRUE.equals(activo); }
}
