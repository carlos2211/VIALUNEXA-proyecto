package cl.vialunexa.reservas.reserva;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.reservas.clientes.Clientes.CatalogoClient;
import cl.vialunexa.reservas.clientes.Clientes.FlotaClient;
import cl.vialunexa.reservas.clientes.Clientes.Habilitacion;
import cl.vialunexa.reservas.clientes.Clientes.Tarifa;
import cl.vialunexa.reservas.reserva.ReservaDtos.AsignacionRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.AsignacionResponse;
import cl.vialunexa.reservas.reserva.ReservaDtos.CotizacionRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.CotizacionResponse;
import cl.vialunexa.reservas.reserva.ReservaDtos.ReasignacionResponse;
import cl.vialunexa.reservas.reserva.ReservaDtos.ReservaRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.ReservaResponse;

@Service
public class ReservaService {

    /** Usuario autenticado (datos del JWT) */
    public record Usuario(long id, String rol, String token, String nombre, String telefono) {
        public Usuario(long id, String rol, String token) {
            this(id, rol, token, null, null);
        }

        boolean esAdmin() { return "admin".equals(rol); }
        boolean esCliente() { return "cliente".equals(rol); }
        boolean esConductor() { return "conductor".equals(rol); }
    }

    private static final Set<String> ESTADOS = Set.of(Reserva.PENDIENTE, Reserva.CONFIRMADA, Reserva.EN_CURSO,
        Reserva.FINALIZADA, Reserva.CANCELADA);
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    private final ReservaRepository reservas;
    private final AsignacionRepository asignaciones;
    private final HistorialRepository historial;
    private final ReasignacionRepository reasignaciones;
    private final Bloqueos bloqueos;
    private final Notificador notificador;
    private final CatalogoClient catalogo;
    private final FlotaClient flota;
    private final ZoneId zona;
    private final int anticipacion;

    public ReservaService(ReservaRepository reservas, AsignacionRepository asignaciones, HistorialRepository historial,
        ReasignacionRepository reasignaciones, Bloqueos bloqueos, Notificador notificador, CatalogoClient catalogo,
        FlotaClient flota, @Value("${app.zona}") String zona, @Value("${app.anticipacion-minutos}") int anticipacion) {
        this.reservas = reservas;
        this.asignaciones = asignaciones;
        this.historial = historial;
        this.reasignaciones = reasignaciones;
        this.bloqueos = bloqueos;
        this.notificador = notificador;
        this.catalogo = catalogo;
        this.flota = flota;
        this.zona = ZoneId.of(zona);
        this.anticipacion = anticipacion;
    }

    // ------------------------------------------------------------------ cotización y creación

    public CotizacionResponse cotizar(CotizacionRequest r) {
        Tarifa t = catalogo.tarifaVigente(r.modalidad());
        return Cotizador.cotizar(t, r.trayecto(), r.km(), espera(r.minutosEspera()));
    }

    @Transactional
    public ReservaResponse crear(ReservaRequest r, Usuario u) {
        if (!u.esCliente()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los clientes pueden solicitar viajes.");
        }
        LocalDateTime inicio = LocalDateTime.of(r.fecha(), r.hora()).withSecond(0).withNano(0);
        LocalDateTime minimo = LocalDateTime.now(zona).plusMinutes(anticipacion);
        if (inicio.isBefore(minimo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La hora de recogida debe ser al menos " + anticipacion + " minutos después de ahora.");
        }
        if (r.fecha().isAfter(LocalDateTime.now(zona).toLocalDate().plusDays(365))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Puedes reservar con un máximo de 12 meses de anticipación.");
        }
        if (r.origen().trim().equalsIgnoreCase(r.destino().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El destino debe ser distinto al lugar de recogida.");
        }
        if (catalogo.servicios().stream().noneMatch(s -> Objects.equals(s.id(), r.tipoServicioId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de servicio no válido.");
        }
        // el servidor recalcula el precio con la tarifa vigente: no se confía en el valor del navegador
        int espera = espera(r.minutosEspera());
        Tarifa t = catalogo.tarifaVigente(r.modalidad());
        CotizacionResponse c = Cotizador.cotizar(t, r.trayecto(), r.km(), espera);
        LocalDateTime fin = inicio.plus(Cotizador.duracion(c.kmTotal(), espera));

        Reserva reserva = reservas.save(new Reserva(nuevoCodigo(), u.id(), r.tipoServicioId(), t.id(), r.modalidad(),
            inicio, fin, r.origen().trim(), r.destino().trim(), r.trayecto(), c.kmTotal(), espera, r.pasajeros(),
            r.contactoNombre().trim(), r.contactoTelefono().trim(),
            r.contactoEmail() == null || r.contactoEmail().isBlank() ? null : r.contactoEmail().trim().toLowerCase(),
            r.notas() == null || r.notas().isBlank() ? null : r.notas().trim(), c.total()));
        historial.save(new HistorialEstado(reserva.getId(), Reserva.PENDIENTE, u.id()));
        notificador.avisar(reserva, "solicitud_recibida");
        return respuesta(reserva);
    }

    // ------------------------------------------------------------------ consultas

    @Transactional(readOnly = true)
    public List<ReservaResponse> listar(Usuario u, String estado) {
        List<Reserva> lista;
        if (u.esAdmin()) {
            lista = estado == null ? reservas.findAllByOrderByInicioDesc() : reservas.findByEstadoOrderByInicioDesc(estado);
        } else if (u.esCliente()) {
            lista = reservas.findByClienteIdOrderByInicioDesc(u.id());
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Los conductores ven sus viajes en /api/servicios-asignados.");
        }
        return respuestas(lista);
    }

    @Transactional(readOnly = true)
    public ReservaResponse obtener(long id, Usuario u) {
        Reserva r = buscar(id);
        if (!u.esAdmin() && !(u.esCliente() && r.getClienteId() == u.id())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada.");
        }
        return respuesta(r);
    }

    /**
     * F03: consulta por código de reserva. El cliente ve solo las suyas, el conductor las que tiene asignadas
     * y el administrador todas; en cualquier otro caso se responde igual que si no existiera.
     */
    @Transactional(readOnly = true)
    public ReservaResponse obtenerPorCodigo(String codigo, Usuario u) {
        String limpio = codigo == null ? "" : codigo.trim().toUpperCase();
        Reserva r = reservas.findByCodigo(limpio)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada."));
        boolean visible = u.esAdmin()
            || (u.esCliente() && r.getClienteId() == u.id())
            || (u.esConductor() && asignadaA(r.getId(), flota.miConductorId(u.token())));
        if (!visible) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada.");
        }
        return respuesta(r);
    }

    /**
     * Viajes de un conductor o de un vehículo: códigos de los que aún no terminan y total del historial.
     * flota-service lo consulta antes de desactivar (no puede tener viajes activos) o eliminar
     * (no puede tener historial; en ese caso se desactiva).
     */
    public record ViajesRecurso(List<String> codigos, long total) {
    }

    @Transactional(readOnly = true)
    public ViajesRecurso viajesDe(Long conductorId, Long vehiculoId) {
        if ((conductorId == null) == (vehiculoId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica un conductor o un vehículo.");
        }
        return conductorId != null
            ? new ViajesRecurso(reservas.activasDe(conductorId),
                asignaciones.countByConductorId(conductorId) + reasignaciones.countByConductorAnterior(conductorId))
            : new ViajesRecurso(reservas.activasDelVehiculo(vehiculoId),
                asignaciones.countByVehiculoId(vehiculoId) + reasignaciones.countByVehiculoAnterior(vehiculoId));
    }

    /** Viajes asignados al conductor autenticado */
    @Transactional(readOnly = true)
    public List<ReservaResponse> serviciosAsignados(Usuario u) {
        Long conductorId = flota.miConductorId(u.token());
        if (conductorId == null) {
            return List.of();
        }
        return respuestas(reservas.asignadasA(conductorId));
    }

    // ------------------------------------------------------------------ asignación (F06)

    /**
     * Asigna conductor y vehículo. Reglas: (1) flota-service confirma que están habilitados;
     * (2) no pueden tener otro viaje activo cuyo horario se traslape, incluida la espera.
     * Si alguna falla responde 409; si no, la reserva pasa a Confirmada.
     * F09: con el viaje en curso solo se permite un reemplazo de emergencia, con motivo obligatorio.
     * Todo cambio de un recurso ya asignado queda registrado en REASIGNACION.
     */
    @Transactional
    public ReservaResponse asignar(long reservaId, AsignacionRequest a, Usuario admin) {
        Reserva r = buscar(reservaId);
        if (r.cerrada()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede reasignar una reserva " + r.getEstado().toLowerCase() + ".");
        }
        boolean enCurso = Reserva.EN_CURSO.equals(r.getEstado());
        String motivo = a.motivo() == null || a.motivo().isBlank() ? null : a.motivo().trim();
        if (enCurso && motivo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el motivo del reemplazo de emergencia.");
        }
        Long vehiculoId = "vehiculo".equals(r.getModalidad()) ? a.vehiculoId() : null;
        if ("vehiculo".equals(r.getModalidad()) && vehiculoId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige el vehículo para un viaje con conductor.");
        }

        Habilitacion h = flota.habilitacion(a.conductorId(), vehiculoId, admin.token());
        if (!h.habilitado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, h.motivo());
        }

        bloqueos.bloquear("CONDUCTOR", a.conductorId());
        if (vehiculoId != null) {
            bloqueos.bloquear("VEHICULO", vehiculoId);
        }
        if (asignaciones.conductorOcupado(a.conductorId(), r.getInicio(), r.getFinEstimado(), r.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El conductor ya tiene un viaje en ese horario.");
        }
        if (vehiculoId != null && asignaciones.vehiculoOcupado(vehiculoId, r.getInicio(), r.getFinEstimado(), r.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El vehículo ya está asignado a otro viaje en ese horario.");
        }

        Asignacion asig = asignaciones.findByReservaId(r.getId()).orElse(null);
        if (asig == null) {
            asignaciones.save(new Asignacion(r.getId(), a.conductorId(), vehiculoId, r.getInicio(), r.getFinEstimado(), admin.id()));
        } else {
            boolean cambia = !Objects.equals(asig.conductorId, a.conductorId()) || !Objects.equals(asig.vehiculoId, vehiculoId);
            if (!cambia && enCurso) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Elige otro conductor o vehículo para el reemplazo.");
            }
            if (cambia) {
                reasignaciones.save(new Reasignacion(r.getId(), asig, a.conductorId(), vehiculoId, r.getEstado(), motivo, admin.id()));
            }
            asig.conductorId = a.conductorId();
            asig.vehiculoId = vehiculoId;
            asig.asignadoPor = admin.id();
        }
        if (Reserva.PENDIENTE.equals(r.getEstado())) {
            cambiar(r, Reserva.CONFIRMADA, admin.id());
            notificador.avisar(r, "reserva_confirmada");
        }
        return respuesta(r);
    }

    @Transactional
    public ReservaResponse quitarAsignacion(long reservaId, Usuario admin) {
        Reserva r = buscar(reservaId);
        if (r.cerrada() || Reserva.EN_CURSO.equals(r.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede quitar la asignación de una reserva " + r.getEstado().toLowerCase() + ".");
        }
        asignaciones.findByReservaId(r.getId()).ifPresent(asignaciones::delete);
        if (Reserva.CONFIRMADA.equals(r.getEstado())) {
            cambiar(r, Reserva.PENDIENTE, admin.id());
        }
        return respuesta(r);
    }

    // ------------------------------------------------------------------ estados (F03)

    @Transactional
    public ReservaResponse cambiarEstado(long reservaId, String nuevo, Usuario u) {
        if (!ESTADOS.contains(nuevo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado no válido.");
        }
        Reserva r = buscar(reservaId);
        if (u.esAdmin()) {
            if (Reserva.CONFIRMADA.equals(nuevo) && asignaciones.findByReservaId(r.getId()).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Asigna un conductor antes de confirmar la reserva.");
            }
        } else if (u.esCliente()) {
            boolean propia = r.getClienteId() == u.id();
            boolean cancelable = Reserva.PENDIENTE.equals(r.getEstado()) || Reserva.CONFIRMADA.equals(r.getEstado());
            if (!propia || !Reserva.CANCELADA.equals(nuevo) || !cancelable) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes cancelar tus reservas pendientes o confirmadas.");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Usa /api/servicios-asignados para avanzar tus viajes.");
        }
        cambiar(r, nuevo, u.id());
        return respuesta(r);
    }

    /** El conductor avanza su viaje: Confirmada → En curso → Finalizada */
    @Transactional
    public ReservaResponse avanzarViaje(long reservaId, String nuevo, Usuario conductor) {
        Reserva r = buscar(reservaId);
        Long conductorId = flota.miConductorId(conductor.token());
        Asignacion a = asignaciones.findByReservaId(r.getId()).orElse(null);
        if (conductorId == null || a == null || !conductorId.equals(a.conductorId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No tienes asignado ese viaje.");
        }
        boolean valido = (Reserva.CONFIRMADA.equals(r.getEstado()) && Reserva.EN_CURSO.equals(nuevo))
            || (Reserva.EN_CURSO.equals(r.getEstado()) && Reserva.FINALIZADA.equals(nuevo));
        if (!valido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede pasar de " + r.getEstado() + " a " + nuevo + ".");
        }
        if (Reserva.EN_CURSO.equals(nuevo)) {
            // antes de iniciar se vuelve a confirmar que sus documentos siguen aprobados
            Habilitacion h = flota.habilitacion(conductorId, a.vehiculoId, conductor.token());
            if (!h.habilitado()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, h.motivo());
            }
        }
        cambiar(r, nuevo, conductor.id());
        return respuesta(r);
    }

    // ------------------------------------------------------------------ auxiliares

    Reserva buscar(long id) {
        return reservas.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada."));
    }

    /** ¿El conductor (por id de flota) tiene asignada la reserva? (lo usa soporte) */
    boolean asignadaA(long reservaId, Long conductorId) {
        return conductorId != null && asignaciones.findByReservaId(reservaId)
            .map(a -> conductorId.equals(a.conductorId)).orElse(false);
    }

    private void cambiar(Reserva r, String estado, long usuarioId) {
        r.cambiarEstado(estado);
        historial.save(new HistorialEstado(r.getId(), estado, usuarioId));
    }

    private static int espera(Integer minutos) {
        return minutos == null ? 0 : minutos;
    }

    private String nuevoCodigo() {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder("RC-");
            for (int i = 0; i < 7; i++) {
                sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
            }
            codigo = sb.toString();
        } while (reservas.existsByCodigo(codigo));
        return codigo;
    }

    ReservaResponse respuesta(Reserva r) {
        return respuestas(List.of(r)).get(0);
    }

    /** Arma las respuestas cargando asignaciones y reemplazos en lote (no una consulta por reserva) */
    List<ReservaResponse> respuestas(List<Reserva> lista) {
        if (lista.isEmpty()) {
            return List.of();
        }
        List<Long> ids = lista.stream().map(Reserva::getId).toList();
        Map<Long, Asignacion> asig = porLotes(ids, asignaciones::findByReservaIdIn).stream()
            .collect(Collectors.toMap(x -> x.reservaId, Function.identity()));
        Map<Long, List<ReasignacionResponse>> rea = porLotes(ids, reasignaciones::findByReservaIdInOrderByCreadoEn).stream()
            .collect(Collectors.groupingBy(x -> x.reservaId, Collectors.mapping(
                x -> new ReasignacionResponse(x.creadoEn, x.estadoReserva, x.conductorAnterior, x.vehiculoAnterior,
                    x.conductorNuevo, x.vehiculoNuevo, x.motivo), Collectors.toList())));
        return lista.stream().map(r -> {
            Asignacion x = asig.get(r.getId());
            AsignacionResponse a = x == null ? null : new AsignacionResponse(x.conductorId, x.vehiculoId, x.inicio, x.fin);
            return new ReservaResponse(r.getId(), r.getCodigo(), r.getClienteId(), r.getTipoServicioId(), r.getModalidad(),
                r.getInicio(), r.getFinEstimado(), r.getOrigen(), r.getDestino(), r.getTrayecto(), r.getKm(),
                r.getMinutosEspera(), r.getPasajeros(), r.getContactoNombre(), r.getContactoTelefono(), r.getContactoEmail(),
                r.getNotas(), r.getPrecio(), r.getEstado(), r.getCreadoEn(), a, rea.getOrDefault(r.getId(), List.of()));
        }).toList();
    }

    /** Oracle admite hasta 1000 valores en un IN: se consulta en lotes */
    private static <T> List<T> porLotes(List<Long> ids, Function<List<Long>, List<T>> consulta) {
        List<T> todo = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 500) {
            todo.addAll(consulta.apply(ids.subList(i, Math.min(ids.size(), i + 500))));
        }
        return todo;
    }
}
