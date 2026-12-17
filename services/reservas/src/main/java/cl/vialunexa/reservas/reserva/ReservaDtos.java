package cl.vialunexa.reservas.reserva;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ReservaDtos {

    private ReservaDtos() {
    }

    static final String TELEFONO = "^\\+?[0-9 ()-]{8,20}$";

    public record CotizacionRequest(
        @NotNull @Pattern(regexp = "vehiculo|conductor", message = "La modalidad debe ser vehiculo o conductor.") String modalidad,
        @NotNull @Pattern(regexp = "ida|vuelta", message = "El trayecto debe ser ida o vuelta.") String trayecto,
        @NotNull(message = "Indica los kilómetros.") @Min(value = 1, message = "Mínimo 1 km.") @Max(value = 2000, message = "Máximo 2000 km.") Integer km,
        @Min(value = 0, message = "No puede ser negativa.") @Max(value = 1440, message = "Máximo 24 horas de espera.") Integer minutosEspera) {
    }

    public record CotizacionResponse(Long tarifaId, String modalidad, int tarifaBase, int kmTotal, int costoKm,
        int costoEspera, int total) {
    }

    public record ReservaRequest(
        @NotNull(message = "Elige el tipo de servicio.") Long tipoServicioId,
        @NotNull @Pattern(regexp = "vehiculo|conductor", message = "La modalidad debe ser vehiculo o conductor.") String modalidad,
        @NotNull(message = "Indica la fecha.") LocalDate fecha,
        @NotNull(message = "Indica la hora de recogida.") LocalTime hora,
        @NotBlank(message = "Ingresa el lugar de recogida.") @Size(min = 5, max = 150, message = "Entre 5 y 150 caracteres.") String origen,
        @NotBlank(message = "Ingresa el destino.") @Size(min = 5, max = 150, message = "Entre 5 y 150 caracteres.") String destino,
        @NotNull @Pattern(regexp = "ida|vuelta") String trayecto,
        @NotNull @Min(value = 1, message = "Mínimo 1 km.") @Max(value = 2000, message = "Máximo 2000 km.") Integer km,
        @Min(0) @Max(1440) Integer minutosEspera,
        @NotNull @Min(value = 1, message = "Mínimo 1 pasajero.") @Max(value = 8, message = "Máximo 8 pasajeros.") Integer pasajeros,
        @NotBlank(message = "Ingresa el nombre de contacto.") @Size(min = 5, max = 60) String contactoNombre,
        @NotBlank(message = "Ingresa el teléfono de contacto.") @Pattern(regexp = TELEFONO, message = "Teléfono no válido.") String contactoTelefono,
        @Email(message = "Correo no válido.") @Size(max = 100) String contactoEmail,
        @Size(max = 500, message = "Máximo 500 caracteres.") String notas) {
    }

    /** motivo: obligatorio para reemplazar al conductor o vehículo de un viaje en curso (F09) */
    public record AsignacionRequest(@NotNull(message = "Elige un conductor.") Long conductorId, Long vehiculoId,
        @Size(max = 300, message = "Máximo 300 caracteres.") String motivo) {
    }

    public record EstadoRequest(@NotBlank String estado) {
    }

    public record AsignacionResponse(Long conductorId, Long vehiculoId, LocalDateTime inicio, LocalDateTime fin) {
    }

    public record ReservaResponse(Long id, String codigo, Long clienteId, Long tipoServicioId, String modalidad,
        LocalDateTime inicio, LocalDateTime finEstimado, String origen, String destino, String trayecto, int km,
        int minutosEspera, int pasajeros, String contactoNombre, String contactoTelefono, String contactoEmail,
        String notas, int precio, String estado, LocalDateTime creadoEn, AsignacionResponse asignacion,
        List<ReasignacionResponse> reasignaciones) {
    }

    public record ReasignacionResponse(LocalDateTime fecha, String estadoReserva, Long conductorAnterior,
        Long vehiculoAnterior, Long conductorNuevo, Long vehiculoNuevo, String motivo) {
    }
}
