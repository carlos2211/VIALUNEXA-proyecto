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

    /** Códigos de los viajes que aún no terminan y total de viajes en el historial */
    public record Viajes(List<String> activos, long total) {
    }

    record Respuesta(List<String> codigos, Long total) {
    }

    private final RestClient http;

    public ReservasClient(@Value("${app.reservas.url}") String url, @Value("${app.http.timeout-ms}") int timeoutMs) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(Math.min(timeoutMs, 2000)));
        fabrica.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.http = RestClient.builder().requestFactory(fabrica).baseUrl(url).build();
    }

    /** Viajes del conductor o del vehículo (uno de los dos). Se reenvía el JWT del administrador. */
    public Viajes viajes(Long conductorId, Long vehiculoId, String token) {
        try {
            Respuesta r = http.get()
                .uri(u -> u.path("/api/reservas/activas")
                    .queryParam(conductorId != null ? "conductor" : "vehiculo", conductorId != null ? conductorId : vehiculoId)
                    .build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve().body(Respuesta.class);
            return r == null ? new Viajes(List.of(), 0)
                : new Viajes(r.codigos() == null ? List.of() : r.codigos(), r.total() == null ? 0 : r.total());
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No fue posible comprobar los viajes en el servicio de reservas. Intenta nuevamente en unos segundos.");
        }
    }
}
