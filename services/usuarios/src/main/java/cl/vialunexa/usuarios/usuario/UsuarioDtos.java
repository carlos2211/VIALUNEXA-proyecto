package cl.vialunexa.usuarios.usuario;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos de entrada y salida de la API de usuarios */
public final class UsuarioDtos {

    private UsuarioDtos() {
    }

    static final String TELEFONO = "^\\+?[0-9 ()-]{8,20}$";

    public record RegistroRequest(
        @NotBlank(message = "Elige si te registras como cliente o conductor.")
        @Pattern(regexp = "cliente|conductor", message = "El perfil debe ser cliente o conductor.")
        String rol,
        @NotBlank(message = "Ingresa tu nombre.")
        @Size(min = 5, max = 60, message = "El nombre debe tener entre 5 y 60 caracteres.")
        String nombre,
        @NotBlank(message = "Ingresa tu correo.")
        @Email(message = "Correo no válido.")
        @Size(max = 100)
        String email,
        @NotBlank(message = "Ingresa tu teléfono.")
        @Pattern(regexp = TELEFONO, message = "Teléfono no válido.")
        String telefono,
        @NotBlank(message = "Ingresa una contraseña.")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
        String password) {
    }

    public record LoginRequest(
        @NotBlank(message = "Ingresa tu correo.") String email,
        @NotBlank(message = "Ingresa tu contraseña.") String password) {
    }

    public record PerfilRequest(
        @NotBlank @Size(min = 5, max = 60, message = "El nombre debe tener entre 5 y 60 caracteres.") String nombre,
        @NotBlank @Pattern(regexp = TELEFONO, message = "Teléfono no válido.") String telefono) {
    }

    public record UsuarioResponse(Long id, String rol, String nombre, String email, String telefono, java.time.LocalDateTime creadoEn) {
        public static UsuarioResponse de(Usuario u) {
            return new UsuarioResponse(u.getId(), u.getRol(), u.getNombre(), u.getEmail(), u.getTelefono(), u.getCreadoEn());
        }
    }

    public record AuthResponse(String token, Instant expiraEn, UsuarioResponse usuario) {
    }
}
