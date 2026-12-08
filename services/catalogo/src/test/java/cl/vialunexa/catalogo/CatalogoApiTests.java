package cl.vialunexa.catalogo;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=Oracle;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CatalogoApiTests {

    @Autowired WebApplicationContext ctx;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
    }

    static final String NUEVA = """
        {"modalidad":"vehiculo","tarifaBase":12000,"valorKm":800,"valorHoraEspera":7000}""";

    @Test
    void tarifasYServiciosSonPublicos() throws Exception {
        mvc.perform(get("/api/tarifas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].modalidad").value("vehiculo"))
            .andExpect(jsonPath("$[0].tarifaBase").value(10000))
            .andExpect(jsonPath("$[1].valorKm").value(500));
        mvc.perform(get("/api/servicios"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(12))
            .andExpect(jsonPath("$[6].nombre").value("Aeropuerto"));
    }

    @Test
    void soloElAdministradorCreaTarifas() throws Exception {
        mvc.perform(post("/api/tarifas").contentType(MediaType.APPLICATION_JSON).content(NUEVA))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/tarifas").contentType(MediaType.APPLICATION_JSON).content(NUEVA)
                .with(jwt().jwt(j -> j.subject("7").claim("rol", "cliente"))
                    .authorities(new SimpleGrantedAuthority("ROLE_cliente"))))
            .andExpect(status().isForbidden());
    }

    @Test
    void laTarifaNuevaPasaASerLaVigenteYSeConservaElHistorial() throws Exception {
        mvc.perform(post("/api/tarifas").contentType(MediaType.APPLICATION_JSON).content(NUEVA)
                .with(jwt().jwt(j -> j.subject("1").claim("rol", "admin"))
                    .authorities(new SimpleGrantedAuthority("ROLE_admin"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.tarifaBase").value(12000));
        mvc.perform(get("/api/tarifas/vigente").param("modalidad", "vehiculo"))
            .andExpect(jsonPath("$.tarifaBase").value(12000))
            .andExpect(jsonPath("$.valorKm").value(800));
        mvc.perform(get("/api/tarifas/historial").param("modalidad", "vehiculo")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_admin"))))
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[1].tarifaBase").value(10000));
    }

    @Test
    void montosInvalidosSeRechazan() throws Exception {
        mvc.perform(post("/api/tarifas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"modalidad\":\"bus\",\"tarifaBase\":-1,\"valorKm\":800,\"valorHoraEspera\":7000}")
                .with(jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_admin"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.modalidad").exists())
            .andExpect(jsonPath("$.errores.tarifaBase").value("No puede ser negativa."));
    }
}
