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

public interface TarifaRepository extends JpaRepository<Tarifa, Long> {
    Optional<Tarifa> findFirstByModalidadOrderByVigenteDesdeDescIdDesc(String modalidad);

    List<Tarifa> findByModalidadOrderByVigenteDesdeDescIdDesc(String modalidad);
}
