package cl.vialunexa.reservas.clientes;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Clientes REST hacia otros microservicios. Cada llamada tiene un tiempo máximo de espera y,
 * si el otro servicio no responde, se rechaza la operación con un mensaje claro (riesgo R19).
 */
public final class Clientes {

    private Clientes() {
    }

    static RestClient.Builder builder(int timeoutMs) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(Math.min(timeoutMs, 2000)));
        fabrica.setReadTimeout(Duration.ofMillis(timeoutMs));
        return RestClient.builder().requestFactory(fabrica);
    }

    static ResponseStatusException noDisponible(String servicio) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "No fue posible comunicarse con " + servicio + ". Intenta nuevamente en unos segundos.");
    }

    // ----------------------------------------------------------------- catálogo

    public record Tarifa(Long id, String modalidad, int tarifaBase, int valorKm, int valorHoraEspera) {
    }

    public record TipoServicio(Long id, String nombre) {
    }

    @Component
    public static class CatalogoClient {
        private final RestClient http;

        @Autowired
        public CatalogoClient(@Value("${app.catalogo.url}") String url, @Value("${app.http.timeout-ms}") int timeoutMs) {
            this(builder(timeoutMs), url);
        }

        public CatalogoClient(RestClient.Builder builder, String url) {
            this.http = builder.baseUrl(url).build();
        }

        public Tarifa tarifaVigente(String modalidad) {
            try {
                return http.get().uri("/api/tarifas/vigente?modalidad={m}", modalidad).retrieve().body(Tarifa.class);
            } catch (RestClientException e) {
                throw noDisponible("el servicio de tarifas");
            }
        }

        public List<TipoServicio> servicios() {
            try {
                TipoServicio[] lista = http.get().uri("/api/servicios").retrieve().body(TipoServicio[].class);
                return lista == null ? List.of() : List.of(lista);
            } catch (RestClientException e) {
                throw noDisponible("el servicio de catálogo");
            }
        }
    }

    // ----------------------------------------------------------------- flota

    public record Habilitacion(Long conductorId, boolean conductorHabilitado, Long vehiculoId,
        Boolean vehiculoHabilitado, boolean habilitado, String motivo) {
    }

    record ConductorPropio(Long id) {
    }

    @Component
    public static class FlotaClient {
        private final RestClient http;

        @Autowired
        public FlotaClient(@Value("${app.flota.url}") String url, @Value("${app.http.timeout-ms}") int timeoutMs) {
            this(builder(timeoutMs), url);
        }

        public FlotaClient(RestClient.Builder builder, String url) {
            this.http = builder.baseUrl(url).build();
        }

        /** flota-service decide si el conductor (y el vehículo) pueden trabajar. Se reenvía el JWT del usuario. */
        public Habilitacion habilitacion(long conductorId, Long vehiculoId, String token) {
            try {
                return http.get()
                    .uri(u -> {
                        u.path("/api/conductores/{id}/habilitacion");
                        if (vehiculoId != null) {
                            u.queryParam("vehiculo", vehiculoId);
                        }
                        return u.build(conductorId);
                    })
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve().body(Habilitacion.class);
            } catch (HttpClientErrorException.NotFound e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El conductor o el vehículo no existen.");
            } catch (HttpClientErrorException.Forbidden e) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes consultar ese conductor.");
            } catch (RestClientException e) {
                throw noDisponible("el servicio de flota para validar al conductor");
            }
        }

        /** Id de la ficha de conductor del usuario autenticado (o null si aún no la crea) */
        public Long miConductorId(String token) {
            try {
                ConductorPropio c = http.get().uri("/api/conductores/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve().body(ConductorPropio.class);
                return c == null ? null : c.id();
            } catch (HttpClientErrorException.NotFound e) {
                return null;
            } catch (RestClientException e) {
                throw noDisponible("el servicio de flota");
            }
        }
    }
}
