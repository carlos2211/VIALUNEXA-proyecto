package cl.vialunexa.reservas.reserva;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Conductor y vehículo asignados a una reserva, con su horario (incluida la espera) */
@Entity
@Table(name = "asignacion")
class Asignacion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "reserva_id")
    Long reservaId;
    @Column(name = "conductor_id")
    Long conductorId;
    @Column(name = "vehiculo_id")
    Long vehiculoId;
    LocalDateTime inicio;
    LocalDateTime fin;
    @Column(name = "asignado_por")
    Long asignadoPor;
    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    LocalDateTime creadoEn;

    protected Asignacion() {
    }

    Asignacion(Long reservaId, Long conductorId, Long vehiculoId, LocalDateTime inicio, LocalDateTime fin, Long asignadoPor) {
        this.reservaId = reservaId;
        this.conductorId = conductorId;
        this.vehiculoId = vehiculoId;
        this.inicio = inicio;
        this.fin = fin;
        this.asignadoPor = asignadoPor;
    }
}

@Entity
@Table(name = "historial_estado")
class HistorialEstado {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "reserva_id")
    Long reservaId;
    String estado;
    @Column(name = "cambiado_por")
    Long cambiadoPor;
    @CreationTimestamp
    @Column(name = "cambiado_en", updatable = false)
    LocalDateTime cambiadoEn;

    protected HistorialEstado() {
    }

    HistorialEstado(Long reservaId, String estado, Long cambiadoPor) {
        this.reservaId = reservaId;
        this.estado = estado;
        this.cambiadoPor = cambiadoPor;
    }
}

/** F09: reemplazo de conductor o vehículo de un viaje ya asignado */
@Entity
@Table(name = "reasignacion")
class Reasignacion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "reserva_id")
    Long reservaId;
    @Column(name = "conductor_anterior")
    Long conductorAnterior;
    @Column(name = "vehiculo_anterior")
    Long vehiculoAnterior;
    @Column(name = "conductor_nuevo")
    Long conductorNuevo;
    @Column(name = "vehiculo_nuevo")
    Long vehiculoNuevo;
    @Column(name = "estado_reserva")
    String estadoReserva;
    String motivo;
    @Column(name = "reasignado_por")
    Long reasignadoPor;
    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    LocalDateTime creadoEn;

    protected Reasignacion() {
    }

    Reasignacion(Long reservaId, Asignacion anterior, Long conductorNuevo, Long vehiculoNuevo, String estadoReserva,
                 String motivo, Long reasignadoPor) {
        this.reservaId = reservaId;
        this.conductorAnterior = anterior.conductorId;
        this.vehiculoAnterior = anterior.vehiculoId;
        this.conductorNuevo = conductorNuevo;
        this.vehiculoNuevo = vehiculoNuevo;
        this.estadoReserva = estadoReserva;
        this.motivo = motivo;
        this.reasignadoPor = reasignadoPor;
    }
}

@Entity
@Table(name = "notificacion")
class Notificacion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "reserva_id")
    Long reservaId;
    String destinatario;
    String tipo;
    @Column(name = "estado_envio")
    String estadoEnvio;
    @CreationTimestamp
    @Column(updatable = false)
    LocalDateTime fecha;

    protected Notificacion() {
    }

    Notificacion(Long reservaId, String destinatario, String tipo, String estadoEnvio) {
        this.reservaId = reservaId;
        this.destinatario = destinatario;
        this.tipo = tipo;
        this.estadoEnvio = estadoEnvio;
    }
}

interface ReservaRepository extends JpaRepository<Reserva, Long> {
    List<Reserva> findByClienteIdOrderByInicioDesc(Long clienteId);

    List<Reserva> findAllByOrderByInicioDesc();

    List<Reserva> findByEstadoOrderByInicioDesc(String estado);

    boolean existsByCodigo(String codigo);

    Optional<Reserva> findByCodigo(String codigo);

    @Query("select r from Reserva r where r.id in (select a.reservaId from Asignacion a where a.conductorId = :conductor) order by r.inicio")
    List<Reserva> asignadasA(@Param("conductor") Long conductorId);

    /** Códigos de los viajes del conductor que aún no terminan (ni cancelados ni finalizados) */
    @Query("""
        select r.codigo from Reserva r where r.estado not in ('Cancelada', 'Finalizada')
        and r.id in (select a.reservaId from Asignacion a where a.conductorId = :conductor) order by r.inicio""")
    List<String> activasDe(@Param("conductor") Long conductorId);

    /** Lo mismo para un vehículo */
    @Query("""
        select r.codigo from Reserva r where r.estado not in ('Cancelada', 'Finalizada')
        and r.id in (select a.reservaId from Asignacion a where a.vehiculoId = :vehiculo) order by r.inicio""")
    List<String> activasDelVehiculo(@Param("vehiculo") Long vehiculoId);
}

interface AsignacionRepository extends JpaRepository<Asignacion, Long> {
    Optional<Asignacion> findByReservaId(Long reservaId);

    List<Asignacion> findByReservaIdIn(List<Long> reservaIds);

    /** Viajes en el historial (de cualquier estado) */
    long countByConductorId(Long conductorId);

    long countByVehiculoId(Long vehiculoId);

    /** ¿El conductor tiene otro viaje activo cuyo horario se cruza con [inicio, fin)? */
    @Query("""
        select count(a) > 0 from Asignacion a, Reserva r
        where r.id = a.reservaId and r.id <> :reserva and r.estado not in ('Cancelada', 'Finalizada')
          and a.conductorId = :conductor and a.inicio < :fin and a.fin > :inicio""")
    boolean conductorOcupado(@Param("conductor") Long conductorId, @Param("inicio") LocalDateTime inicio,
        @Param("fin") LocalDateTime fin, @Param("reserva") Long reservaId);

    @Query("""
        select count(a) > 0 from Asignacion a, Reserva r
        where r.id = a.reservaId and r.id <> :reserva and r.estado not in ('Cancelada', 'Finalizada')
          and a.vehiculoId = :vehiculo and a.inicio < :fin and a.fin > :inicio""")
    boolean vehiculoOcupado(@Param("vehiculo") Long vehiculoId, @Param("inicio") LocalDateTime inicio,
        @Param("fin") LocalDateTime fin, @Param("reserva") Long reservaId);
}

interface HistorialRepository extends JpaRepository<HistorialEstado, Long> {
}

interface ReasignacionRepository extends JpaRepository<Reasignacion, Long> {
    List<Reasignacion> findByReservaIdInOrderByCreadoEn(List<Long> reservaIds);

    long countByConductorAnterior(Long conductorId);

    long countByVehiculoAnterior(Long vehiculoId);
}

interface NotificacionRepository extends JpaRepository<Notificacion, Long> {
    List<Notificacion> findByReservaId(Long reservaId);
}

interface TicketRepository extends JpaRepository<Soporte.Ticket, Long> {
    List<Soporte.Ticket> findAllByOrderByCreadoEnDesc();

    List<Soporte.Ticket> findByAutorIdOrderByCreadoEnDesc(Long autorId);
}
