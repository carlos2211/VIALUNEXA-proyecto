package cl.vialunexa.reservas.web;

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
                .requestMatchers(HttpMethod.POST, "/api/cotizaciones").permitAll()
                .requestMatchers("/api/reservas/*/asignacion").hasRole("admin")
                .requestMatchers(HttpMethod.GET, "/api/reservas/activas").hasRole("admin")
                .requestMatchers(HttpMethod.PATCH, "/api/soporte/*").hasRole("admin")
                .requestMatchers("/api/servicios-asignados/**").hasRole("conductor")
                .requestMatchers("/api/reservas/**", "/api/soporte/**").authenticated()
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
