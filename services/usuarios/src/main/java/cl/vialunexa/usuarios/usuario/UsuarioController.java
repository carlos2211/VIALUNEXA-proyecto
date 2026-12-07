package cl.vialunexa.usuarios.usuario;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import cl.vialunexa.usuarios.usuario.UsuarioDtos.AuthResponse;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.LoginRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.PerfilRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.RegistroRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.UsuarioResponse;
import jakarta.validation.Valid;

@RestController
public class UsuarioController {

    private final UsuarioService servicio;
    private final RSAKey clave;

    public UsuarioController(UsuarioService servicio, RSAKey clave) {
        this.servicio = servicio;
        this.clave = clave;
    }

    @PostMapping("/api/auth/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse registro(@Valid @RequestBody RegistroRequest r) {
        return servicio.registrar(r);
    }

    @PostMapping("/api/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) {
        return servicio.login(r);
    }

    @GetMapping("/api/usuarios/me")
    public UsuarioResponse yo(@AuthenticationPrincipal Jwt jwt) {
        return servicio.obtener(Long.parseLong(jwt.getSubject()));
    }

    @PatchMapping("/api/usuarios/me")
    public UsuarioResponse actualizar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PerfilRequest r) {
        return servicio.actualizarPerfil(Long.parseLong(jwt.getSubject()), r);
    }

    /** Solo administrador (ver SecurityConfig) */
    @GetMapping("/api/usuarios/{id}")
    public UsuarioResponse porId(@PathVariable long id) {
        return servicio.obtener(id);
    }

    /** Clave pública para que el gateway y los demás servicios validen los JWT */
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return new JWKSet(clave.toPublicJWK()).toJSONObject();
    }
}
