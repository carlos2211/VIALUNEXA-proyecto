package cl.vialunexa.usuarios.seguridad;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import cl.vialunexa.usuarios.usuario.Usuario;

/** Emite el JWT de sesión: sub = id del usuario, rol, nombre y correo */
@Service
public class TokenService {

    public static final String EMISOR = "vialunexa-usuarios";

    private final JwtEncoder encoder;
    private final Duration duracion;

    public TokenService(JwtEncoder encoder, @Value("${app.jwt.duracion-horas}") long horas) {
        this.encoder = encoder;
        this.duracion = Duration.ofHours(horas);
    }

    public record Token(String valor, Instant expiraEn) {
    }

    public Token emitir(Usuario usuario) {
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(duracion);
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(EMISOR)
            .issuedAt(ahora)
            .expiresAt(expira)
            .subject(String.valueOf(usuario.getId()))
            .claim("rol", usuario.getRol())
            .claim("nombre", usuario.getNombre())
            .claim("email", usuario.getEmail())
            .claim("telefono", usuario.getTelefono())
            .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return new Token(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), expira);
    }
}
