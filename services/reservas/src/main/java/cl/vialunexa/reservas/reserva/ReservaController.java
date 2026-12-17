package cl.vialunexa.reservas.reserva;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import cl.vialunexa.reservas.reserva.ReservaDtos.AsignacionRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.CotizacionRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.CotizacionResponse;
import cl.vialunexa.reservas.reserva.ReservaDtos.EstadoRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.ReservaRequest;
import cl.vialunexa.reservas.reserva.ReservaDtos.ReservaResponse;
import cl.vialunexa.reservas.reserva.ReservaService.Usuario;
import cl.vialunexa.reservas.reserva.Soporte.RespuestaRequest;
import cl.vialunexa.reservas.reserva.Soporte.SoporteService;
import cl.vialunexa.reservas.reserva.Soporte.TicketRequest;
import cl.vialunexa.reservas.reserva.Soporte.TicketResponse;
import jakarta.validation.Valid;

@RestController
public class ReservaController {

    private final ReservaService reservas;
    private final SoporteService soporte;

    public ReservaController(ReservaService reservas, SoporteService soporte) {
        this.reservas = reservas;
        this.soporte = soporte;
    }

    private static Usuario usuario(Jwt jwt) {
        return new Usuario(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("rol"), jwt.getTokenValue(),
            jwt.getClaimAsString("nombre"), jwt.getClaimAsString("telefono"));
    }

    /** Cotización (pública): km por ruta + tarifa vigente */
    @PostMapping("/api/cotizaciones")
    public CotizacionResponse cotizar(@Valid @RequestBody CotizacionRequest r) {
        return reservas.cotizar(r);
    }

    @PostMapping("/api/reservas")
    @ResponseStatus(HttpStatus.CREATED)
    public ReservaResponse crear(@Valid @RequestBody ReservaRequest r, @AuthenticationPrincipal Jwt jwt) {
        return reservas.crear(r, usuario(jwt));
    }

    /** Cliente: sus reservas · Administrador: todas (filtro opcional por estado) */
    @GetMapping("/api/reservas")
    public List<ReservaResponse> listar(@RequestParam(required = false) String estado, @AuthenticationPrincipal Jwt jwt) {
        return reservas.listar(usuario(jwt), estado);
    }

    @GetMapping("/api/reservas/{id}")
    public ReservaResponse obtener(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return reservas.obtener(id, usuario(jwt));
    }

    /** F03: consulta por código (el cliente solo las suyas, el conductor las asignadas, el admin todas) */
    @GetMapping("/api/reservas/codigo/{codigo}")
    public ReservaResponse porCodigo(@PathVariable String codigo, @AuthenticationPrincipal Jwt jwt) {
        return reservas.obtenerPorCodigo(codigo, usuario(jwt));
    }

    @PatchMapping("/api/reservas/{id}/estado")
    public ReservaResponse estado(@PathVariable long id, @Valid @RequestBody EstadoRequest r, @AuthenticationPrincipal Jwt jwt) {
        return reservas.cambiarEstado(id, r.estado(), usuario(jwt));
    }

    @PostMapping("/api/reservas/{id}/asignacion")
    public ReservaResponse asignar(@PathVariable long id, @Valid @RequestBody AsignacionRequest r, @AuthenticationPrincipal Jwt jwt) {
        return reservas.asignar(id, r, usuario(jwt));
    }

    @DeleteMapping("/api/reservas/{id}/asignacion")
    public ReservaResponse quitarAsignacion(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return reservas.quitarAsignacion(id, usuario(jwt));
    }

    /** Solo administrador (ver SecurityConfig) */
    @GetMapping("/api/reservas/activas")
    public ReservaService.ViajesRecurso activas(@RequestParam(required = false) Long conductor,
        @RequestParam(required = false) Long vehiculo) {
        return reservas.viajesDe(conductor, vehiculo);
    }

    @GetMapping("/api/servicios-asignados")
    public List<ReservaResponse> asignados(@AuthenticationPrincipal Jwt jwt) {
        return reservas.serviciosAsignados(usuario(jwt));
    }

    @PatchMapping("/api/servicios-asignados/{id}/estado")
    public ReservaResponse avanzar(@PathVariable long id, @Valid @RequestBody EstadoRequest r, @AuthenticationPrincipal Jwt jwt) {
        return reservas.avanzarViaje(id, r.estado(), usuario(jwt));
    }

    @PostMapping("/api/soporte")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse crearTicket(@Valid @RequestBody TicketRequest r, @AuthenticationPrincipal Jwt jwt) {
        return soporte.crear(r, usuario(jwt));
    }

    @GetMapping("/api/soporte")
    public List<TicketResponse> tickets(@AuthenticationPrincipal Jwt jwt) {
        return soporte.listar(usuario(jwt));
    }

    @PatchMapping("/api/soporte/{id}")
    public TicketResponse responder(@PathVariable long id, @Valid @RequestBody RespuestaRequest r) {
        return soporte.responder(id, r);
    }
}
