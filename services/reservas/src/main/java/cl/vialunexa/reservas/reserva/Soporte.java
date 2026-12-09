package cl.vialunexa.reservas.reserva;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.NumericBooleanConverter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.reservas.clientes.Clientes.FlotaClient;
import cl.vialunexa.reservas.reserva.ReservaService.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Casos de soporte asociados a un viaje (F09) */
public final class Soporte {

    private Soporte() {
    }

    public record TicketRequest(
        @NotNull(message = "Indica el viaje.") Long reservaId,
        @NotBlank(message = "Elige una categoría.") @Size(max = 60) String categoria,
        boolean urgente,
        @NotBlank(message = "Describe lo ocurrido.") @Size(min = 10, max = 1000, message = "Entre 10 y 1000 caracteres.") String mensaje,
        @Size(max = 80) String extraLabel,
        @Size(max = 200) String extra) {
    }

    public record RespuestaRequest(@NotBlank String estado, @Size(max = 1000) String respuesta) {
    }

    public record TicketResponse(Long id, Long reservaId, String codigoReserva, Long autorId, String rolAutor,
        String autorNombre, String autorTelefono,
        String categoria, boolean urgente, String mensaje, String extraLabel, String extra, String estado,
        String respuesta, LocalDateTime creadoEn, LocalDateTime actualizadoEn) {
    }

    @Entity
    @Table(name = "ticket_soporte")
    public static class Ticket {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id;
        @Column(name = "reserva_id")
        Long reservaId;
        @Column(name = "autor_id")
        Long autorId;
        @Column(name = "rol_autor")
        String rolAutor;
        @Column(name = "autor_nombre")
        String autorNombre;
        @Column(name = "autor_telefono")
        String autorTelefono;
        String categoria;
        @Convert(converter = NumericBooleanConverter.class)
        Boolean urgente = false;
        String mensaje;
        @Column(name = "extra_label")
        String extraLabel;
        String extra;
        String estado = "Abierto";
        String respuesta;
        @CreationTimestamp
        @Column(name = "creado_en", updatable = false)
        LocalDateTime creadoEn;
        @UpdateTimestamp
        @Column(name = "actualizado_en")
        LocalDateTime actualizadoEn;

        protected Ticket() {
        }
    }

    @Service
    public static class SoporteService {

        private static final Set<String> ESTADOS = Set.of("Abierto", "En revisión", "Resuelto");

        private final TicketRepository tickets;
        private final ReservaService reservas;
        private final FlotaClient flota;

        public SoporteService(TicketRepository tickets, ReservaService reservas, FlotaClient flota) {
            this.tickets = tickets;
            this.reservas = reservas;
            this.flota = flota;
        }

        @Transactional
        public TicketResponse crear(TicketRequest r, Usuario u) {
            Reserva reserva = reservas.buscar(r.reservaId());
            boolean permitido = (u.esCliente() && reserva.getClienteId() == u.id())
                || (u.esConductor() && reservas.asignadaA(reserva.getId(), flota.miConductorId(u.token())));
            if (!permitido) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes reportar problemas de tus propios viajes.");
            }
            Ticket t = new Ticket();
            t.reservaId = reserva.getId();
            t.autorId = u.id();
            t.rolAutor = u.rol();
            t.autorNombre = u.nombre();
            t.autorTelefono = u.telefono();
            t.categoria = r.categoria().trim();
            t.urgente = r.urgente();
            t.mensaje = r.mensaje().trim();
            t.extraLabel = r.extraLabel();
            t.extra = r.extra() == null || r.extra().isBlank() ? null : r.extra().trim();
            return respuesta(tickets.save(t), reserva);
        }

        @Transactional(readOnly = true)
        public List<TicketResponse> listar(Usuario u) {
            List<Ticket> lista = u.esAdmin() ? tickets.findAllByOrderByCreadoEnDesc() : tickets.findByAutorIdOrderByCreadoEnDesc(u.id());
            return lista.stream().map(t -> respuesta(t, reservas.buscar(t.reservaId))).toList();
        }

        @Transactional
        public TicketResponse responder(long id, RespuestaRequest r) {
            if (!ESTADOS.contains(r.estado())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado no válido.");
            }
            Ticket t = tickets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Caso no encontrado."));
            t.estado = r.estado();
            if (r.respuesta() != null && !r.respuesta().isBlank()) {
                t.respuesta = r.respuesta().trim();
            }
            return respuesta(t, reservas.buscar(t.reservaId));
        }

        private static TicketResponse respuesta(Ticket t, Reserva r) {
            return new TicketResponse(t.id, t.reservaId, r.getCodigo(), t.autorId, t.rolAutor, t.autorNombre, t.autorTelefono, t.categoria,
                Boolean.TRUE.equals(t.urgente), t.mensaje, t.extraLabel, t.extra, t.estado, t.respuesta, t.creadoEn,
                t.actualizadoEn);
        }
    }
}
