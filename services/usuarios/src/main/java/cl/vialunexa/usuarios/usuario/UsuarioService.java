package cl.vialunexa.usuarios.usuario;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.usuarios.seguridad.TokenService;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.AuthResponse;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.LoginRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.PerfilRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.RegistroRequest;
import cl.vialunexa.usuarios.usuario.UsuarioDtos.UsuarioResponse;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public UsuarioService(UsuarioRepository usuarios, PasswordEncoder passwords, TokenService tokens) {
        this.usuarios = usuarios;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    static String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public AuthResponse registrar(RegistroRequest r) {
        String email = normalizarEmail(r.email());
        if (usuarios.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese correo.");
        }
        Usuario u = usuarios.save(new Usuario(r.rol(), r.nombre().trim(), email, r.telefono().trim(),
            passwords.encode(r.password())));
        return sesion(u);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest r) {
        Usuario u = usuarios.findByEmail(normalizarEmail(r.email()))
            .filter(x -> x.isActivo() && passwords.matches(r.password(), x.getPasswordHash()))
            // mismo mensaje para correo o contraseña incorrectos: no revela qué cuentas existen
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos."));
        return sesion(u);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse obtener(long id) {
        return usuarios.findById(id).map(UsuarioResponse::de)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
    }

    @Transactional
    public UsuarioResponse actualizarPerfil(long id, PerfilRequest r) {
        Usuario u = usuarios.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        u.actualizarPerfil(r.nombre().trim(), r.telefono().trim());
        return UsuarioResponse.de(u);
    }

    private AuthResponse sesion(Usuario u) {
        TokenService.Token t = tokens.emitir(u);
        return new AuthResponse(t.valor(), t.expiraEn(), UsuarioResponse.de(u));
    }
}
