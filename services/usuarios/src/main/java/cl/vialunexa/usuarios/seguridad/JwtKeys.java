package cl.vialunexa.usuarios.seguridad;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

/**
 * Claves RSA para firmar (privada) y verificar (pública) los JWT.
 * Solo este servicio conoce la clave privada; los demás validan con la pública,
 * que se publica en /.well-known/jwks.json.
 */
@Configuration
public class JwtKeys {

    private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

    @Bean
    RSAKey rsaKey(@Value("${app.jwt.private-key}") String privada, @Value("${app.jwt.public-key}") String publica)
        throws Exception {
        if (privada.isBlank() || publica.isBlank()) {
            log.warn("JWT_PRIVATE_KEY/JWT_PUBLIC_KEY no configuradas: se genera un par de claves temporal. "
                + "Los tokens emitidos dejarán de ser válidos al reiniciar el servicio.");
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            KeyPair par = generador.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) par.getPublic())
                .privateKey(par.getPrivate())
                .keyID(UUID.randomUUID().toString())
                .build();
        }
        KeyFactory fabrica = KeyFactory.getInstance("RSA");
        var clavePrivada = fabrica.generatePrivate(new PKCS8EncodedKeySpec(pem(privada)));
        var clavePublica = (RSAPublicKey) fabrica.generatePublic(new X509EncodedKeySpec(pem(publica)));
        return new RSAKey.Builder(clavePublica).privateKey(clavePrivada).keyID("vialunexa-1").build();
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey clave) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(clave)));
    }

    @Bean
    JwtDecoder jwtDecoder(RSAKey clave) throws Exception {
        return NimbusJwtDecoder.withPublicKey(clave.toRSAPublicKey()).build();
    }

    /** Quita los encabezados PEM y decodifica el contenido Base64 */
    static byte[] pem(String texto) {
        String limpio = texto.replaceAll("-----[A-Z ]+-----", "").replace("\\n", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(limpio);
    }
}
