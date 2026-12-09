package cl.vialunexa.flota.archivos;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/** Contenido de un archivo subido, guardado como BLOB */
@Entity
@Table(name = "archivo")
class ArchivoGuardado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Lob
    @Column(name = "contenido", nullable = false)
    private byte[] contenido;

    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    private LocalDateTime creadoEn;

    protected ArchivoGuardado() {
    }

    ArchivoGuardado(byte[] contenido) {
        this.contenido = contenido;
    }

    Long getId() { return id; }

    byte[] getContenido() { return contenido; }
}

interface ArchivoRepository extends JpaRepository<ArchivoGuardado, Long> {
}
