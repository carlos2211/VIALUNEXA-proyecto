package cl.vialunexa.flota.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http) throws Exception {
        return http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health/**", "/api/version", "/", "/error").permitAll()
                // propios del conductor
                .requestMatchers("/api/conductores/me", "/api/vehiculos/me", "/api/conductores/me/foto", "/api/vehiculos/me/foto").hasRole("conductor")
                // fotos: datos públicos del servicio (como el nombre y la patente) para cualquier usuario conectado
                .requestMatchers(HttpMethod.GET, "/api/conductores/*/foto", "/api/vehiculos/*/foto").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/documentos").hasRole("conductor")
                // revisión y listados: administrador
                .requestMatchers(HttpMethod.GET, "/api/conductores", "/api/vehiculos", "/api/documentos/pendientes").hasRole("admin")
                .requestMatchers(HttpMethod.PATCH, "/api/documentos/*/revision", "/api/conductores/*/activo", "/api/vehiculos/*/activo").hasRole("admin")
                .requestMatchers(HttpMethod.DELETE, "/api/conductores/*").hasRole("admin")
                // archivo y habilitación: admin o el conductor dueño (se valida en el controlador)
                .requestMatchers("/api/documentos/*/archivo", "/api/conductores/*/habilitacion").hasAnyRole("admin", "conductor")
                // datos públicos del conductor asignado (los ve el cliente en su reserva)
                .requestMatchers(HttpMethod.GET, "/api/conductores/*/resumen").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(rolComoAutoridad())))
            .build();
    }

    static JwtAuthenticationConverter rolComoAutoridad() {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("rol");
        roles.setAuthorityPrefix("ROLE_");
        var convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(roles);
        return convertidor;
    }
}
