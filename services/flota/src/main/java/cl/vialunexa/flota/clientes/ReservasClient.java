package cl.vialunexa.flota.clientes;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cliente REST hacia reservas-service. Tiene un tiempo máximo de espera y, si reservas no responde,
 * se rechaza la operación con un mensaje claro en vez de continuar a ciegas (riesgo R19).
 */
@Component
public class ReservasClient {

    record ViajesActivos(Long conductorId, List<String> codigos) {
    }

    private final RestClient http;

    public ReservasClient(@Value("${app.reservas.url}") String url, @Value("${app.http.timeout-ms}") int timeoutMs) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(Math.min(timeoutMs, 2000)));
        fabrica.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.http = RestClient.builder().requestFactory(fabrica).baseUrl(url).build();
    }

    /** Códigos de los viajes del conductor que aún no terminan. Se reenvía el JWT del administrador. */
    public List<String> viajesActivos(long conductorId, String token) {
        try {
            ViajesActivos r = http.get().uri("/api/reservas/activas?conductor={id}", conductorId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve().body(ViajesActivos.class);
            return r == null || r.codigos() == null ? List.of() : r.codigos();
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No fue posible comprobar los viajes del conductor en el servicio de reservas. Intenta nuevamente en unos segundos.");
        }
    }
}
