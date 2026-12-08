package cl.vialunexa.gateway;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Seguridad en la entrada: las rutas públicas pasan sin token; el resto exige un JWT válido
 * (firmado por usuarios-service). Cada servicio vuelve a verificar el rol (seguridad por diseño).
 * CORS se resuelve solo aquí, para el dominio del frontend.
 */
@Configuration
public class SeguridadGateway {

    @Bean
    SecurityWebFilterChain seguridad(ServerHttpSecurity http) {
        return http
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .cors(c -> {
            })
            .authorizeExchange(a -> a
                .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .pathMatchers("/actuator/health/**", "/api/version", "/").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/registro", "/api/cotizaciones").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/tarifas", "/api/tarifas/vigente", "/api/servicios").permitAll()
                .pathMatchers("/api/**").authenticated()
                .anyExchange().denyAll())
            .oauth2ResourceServer(o -> o.jwt(j -> {
            }))
            .build();
    }

    @Bean
    CorsConfigurationSource cors(@Value("${app.cors-origins}") List<String> origenes) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(origenes);
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", c);
        return fuente;
    }

    /** Versión publicada del gateway (la muestra el pie de página del frontend) */
    @RestController
    static class InfoController {
        private final String commit;
        private final Instant inicio = Instant.now();

        InfoController(@Value("${app.commit}") String commit) {
            this.commit = commit;
        }

        @GetMapping("/")
        Map<String, Object> portada() {
            return Map.of("servicio", "api-gateway", "estado", "en línea");
        }

        @GetMapping("/api/version")
        Map<String, Object> version() {
            return Map.of("servicio", "api-gateway", "commit", commit, "inicio", inicio.toString());
        }
    }
}
