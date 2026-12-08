package cl.vialunexa.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Las rutas apuntan a servicios que no están levantados en esta prueba: una ruta configurada
 * responde con error de conexión (5xx), una ruta inexistente responde 404 y una protegida sin token, 401.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "USUARIOS_URL=http://localhost:1", "CATALOGO_URL=http://localhost:1",
    "FLOTA_URL=http://localhost:1", "RESERVAS_URL=http://localhost:1",
    "CORS_ORIGINS=https://vialunexa-web.onrender.com" })
class GatewayTests {

    @Value("${local.server.port}")
    int puerto;
    WebTestClient web;

    @BeforeEach
    void setUp() {
        web = WebTestClient.bindToServer().baseUrl("http://localhost:" + puerto).build();
    }

    @Test
    void versionYSaludSonPublicas() {
        web.get().uri("/api/version").exchange().expectStatus().isOk()
            .expectBody().jsonPath("$.servicio").isEqualTo("api-gateway");
        web.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    @Test
    void rutasPublicasSeEnrutanSinToken() {
        // el servicio de destino no existe en la prueba: llega al enrutamiento (5xx), no lo bloquea la seguridad
        web.get().uri("/api/tarifas").exchange().expectStatus().is5xxServerError();
        web.post().uri("/api/auth/login").bodyValue("{}").header("Content-Type", "application/json")
            .exchange().expectStatus().is5xxServerError();
    }

    @Test
    void rutasProtegidasExigenToken() {
        web.get().uri("/api/reservas").exchange().expectStatus().isUnauthorized();
        web.get().uri("/api/conductores").exchange().expectStatus().isUnauthorized();
        web.get().uri("/api/reservas").header("Authorization", "Bearer token-falso").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void corsSoloParaElFrontendAutorizado() {
        web.options().uri("/api/tarifas")
            .header("Origin", "https://vialunexa-web.onrender.com")
            .header("Access-Control-Request-Method", "GET")
            .exchange().expectStatus().isOk()
            .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://vialunexa-web.onrender.com");
        web.options().uri("/api/tarifas")
            .header("Origin", "https://sitio-ajeno.com")
            .header("Access-Control-Request-Method", "GET")
            .exchange().expectStatus().isForbidden();
    }
}
