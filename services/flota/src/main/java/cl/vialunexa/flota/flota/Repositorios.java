package cl.vialunexa.flota.flota;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface ConductorRepository extends JpaRepository<Conductor, Long> {
    Optional<Conductor> findByUsuarioId(Long usuarioId);
}

interface VehiculoRepository extends JpaRepository<Vehiculo, Long> {
    List<Vehiculo> findByConductorIdOrderById(Long conductorId);

    Optional<Vehiculo> findByPatente(String patente);
}

interface DocumentoRepository extends JpaRepository<Documento, Long> {
    Optional<Documento> findFirstByTipoAndConductorIdOrderBySubidoEnDescIdDesc(String tipo, Long conductorId);

    Optional<Documento> findFirstByTipoAndVehiculoIdOrderBySubidoEnDescIdDesc(String tipo, Long vehiculoId);

    List<Documento> findByEstadoOrderBySubidoEn(String estado);

    List<Documento> findByConductorId(Long conductorId);

    List<Documento> findByVehiculoIdIn(List<Long> vehiculoIds);
}
