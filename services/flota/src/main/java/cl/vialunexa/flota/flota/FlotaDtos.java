package cl.vialunexa.flota.flota;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class FlotaDtos {

    private FlotaDtos() {
    }

    public record ConductorRequest(
        @NotBlank(message = "Ingresa tu nombre.") @Size(min = 5, max = 60, message = "El nombre debe tener entre 5 y 60 caracteres.") String nombre,
        @NotBlank(message = "Ingresa tu teléfono.") @Pattern(regexp = "^\\+?[0-9 ()-]{8,20}$", message = "Teléfono no válido.") String telefono,
        @NotBlank(message = "Elige la clase de licencia.") @Pattern(regexp = "B|A1|A2|A3|A4|A5", message = "Clase de licencia no válida.") String claseLicencia,
        @Size(max = 80, message = "Máximo 80 caracteres.") String descripcion) {
    }

    public record VehiculoRequest(
        @NotBlank(message = "Ingresa la marca y el modelo.") @Size(min = 2, max = 50, message = "Entre 2 y 50 caracteres.") String marcaModelo,
        @NotBlank(message = "Ingresa la patente.") String patente,
        @NotNull(message = "Ingresa el año.") Integer anio,
        @Min(value = 1, message = "Mínimo 1 pasajero.") @Max(value = 20, message = "Máximo 20 pasajeros.") Integer capacidad,
        @Size(max = 80, message = "Máximo 80 caracteres.") String descripcion) {
    }

    public record ActivoRequest(@NotNull(message = "Indica si queda activo o desactivado.") Boolean activo) {
    }

    public record RevisionRequest(@NotNull(message = "Indica si apruebas el documento.") Boolean aprobado, String nota) {
    }

    /** Estado del último documento enviado */
    public record EstadoDocumento(Long documentoId, String estado, String nota, LocalDateTime subidoEn) {
        static final EstadoDocumento SIN_DOCUMENTO = new EstadoDocumento(null, "Sin documento", null, null);

        static EstadoDocumento de(Documento d) {
            return new EstadoDocumento(d.getId(), d.getEstado(), d.getNotaRevision(), d.getSubidoEn());
        }
    }

    /** foto: ruta para descargarla (con versión, para que el navegador no muestre una antigua) o null si no tiene */
    public record VehiculoResponse(Long id, Long conductorId, String marcaModelo, String patente, int anio,
        int capacidad, String descripcion, boolean activo, EstadoDocumento permiso, String foto) {
    }

    public record ConductorResponse(Long id, Long usuarioId, String nombre, String telefono, String claseLicencia,
        String descripcion, boolean activo, EstadoDocumento licencia, List<VehiculoResponse> vehiculos, String foto) {
    }

    public record DocumentoResponse(Long id, String tipo, Long conductorId, Long vehiculoId, String nombreArchivo,
        String mimeType, LocalDateTime subidoEn, String estado, String nota, String titular) {
    }

    /** Datos públicos del conductor asignado y su vehículo: los ve el cliente en su reserva */
    public record ResumenVehiculo(Long id, String marcaModelo, String patente, int anio, String descripcion, String foto) {
    }

    public record ResumenConductor(Long id, String nombre, String descripcion, ResumenVehiculo vehiculo, String foto) {
    }

    /** Respuesta que usa reservas-service antes de asignar o iniciar un viaje */
    public record Habilitacion(Long conductorId, boolean conductorHabilitado, Long vehiculoId,
        Boolean vehiculoHabilitado, boolean habilitado, String motivo) {
    }
}
