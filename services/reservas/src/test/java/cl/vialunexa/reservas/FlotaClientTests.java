package cl.vialunexa.reservas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.reservas.clientes.Clientes.FlotaClient;

/** Comunicación reservas → flota: reenvía el JWT y responde 503 si flota no está disponible (riesgo R19) */
class FlotaClientTests {

    @Test
    void consultaLaHabilitacionReenviandoElToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer flota = MockRestServiceServer.bindTo(builder).build();
        flota.expect(requestTo("http://flota/api/conductores/8/habilitacion?vehiculo=5"))
            .andExpect(header("Authorization", "Bearer abc"))
            .andRespond(withSuccess("""
                {"conductorId":8,"conductorHabilitado":true,"vehiculoId":5,"vehiculoHabilitado":true,"habilitado":true}
                """, MediaType.APPLICATION_JSON));

        var h = new FlotaClient(builder, "http://flota").habilitacion(8, 5L, "abc");
        assertThat(h.habilitado()).isTrue();
        flota.verify();
    }

    @Test
    void siFlotaNoRespondeSeRechazaConUnMensajeClaro() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer flota = MockRestServiceServer.bindTo(builder).build();
        flota.expect(requestTo("http://flota/api/conductores/8/habilitacion"))
            .andRespond(withException(new SocketTimeoutException("sin respuesta")));

        assertThatThrownBy(() -> new FlotaClient(builder, "http://flota").habilitacion(8, null, "abc"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
