package cl.vialunexa.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import cl.vialunexa.usuarios.usuario.UsuarioRepository;

@SpringBootTest
class UsuariosApiTests {

    @Autowired WebApplicationContext ctx;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtDecoder decoder;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
    }

    private String registrar(String email) throws Exception {
        String body = """
            {"rol":"cliente","nombre":"Ana Pérez Soto","email":"%s","telefono":"+56 9 1234 5678","password":"secreta123"}
            """.formatted(email);
        String res = mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.usuario.rol").value("cliente"))
            .andExpect(jsonPath("$.usuario.creadoEn").exists())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(res, "$.token");
    }

    @Test
    void registroEmiteUnJwtFirmadoConElRol() throws Exception {
        String token = registrar("ana@correo.cl");
        var jwt = decoder.decode(token);
        assertThat(jwt.getClaimAsString("rol")).isEqualTo("cliente");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("vialunexa-usuarios");
        assertThat(jwt.getClaimAsString("telefono")).isEqualTo("+56 9 1234 5678");
        // la contraseña se guarda cifrada con BCrypt, nunca en texto plano
        var guardado = usuarios.findByEmail("ana@correo.cl").orElseThrow();
        assertThat(guardado.getPasswordHash()).startsWith("$2").isNotEqualTo("secreta123");
        assertThat(passwords.matches("secreta123", guardado.getPasswordHash())).isTrue();
    }

    @Test
    void correoDuplicadoResponde409() throws Exception {
        registrar("dup@correo.cl");
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content("""
            {"rol":"conductor","nombre":"Otro Nombre","email":"DUP@correo.cl","telefono":"+56 9 1234 5678","password":"secreta123"}
            """)).andExpect(status().isConflict());
    }

    @Test
    void datosInvalidosRespondenConElErrorDeCadaCampo() throws Exception {
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content("""
            {"rol":"admin","nombre":"A","email":"no-es-correo","telefono":"x","password":"123"}
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.rol").value("El perfil debe ser cliente o conductor."))
            .andExpect(jsonPath("$.errores.email").value("Correo no válido."));
    }

    @Test
    void loginConCuentaDemoYPerfilPropio() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Admin@Vialunexa.cl\",\"password\":\"admin123\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(res, "$.token");
        mvc.perform(get("/api/usuarios/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rol").value("admin"));
    }

    @Test
    void unClienteVeSuPerfilPeroNoElDeOtros() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"cliente@vialunexa.cl\",\"password\":\"cliente123\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(res, "$.token");
        mvc.perform(get("/api/usuarios/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rol").value("cliente"));
        mvc.perform(get("/api/usuarios/1").header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden());
    }

    @Test
    void contrasenaIncorrectaResponde401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@vialunexa.cl\",\"password\":\"incorrecta\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenNoSePuedeVerElPerfilYElJwksEsPublico() throws Exception {
        mvc.perform(get("/api/usuarios/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/.well-known/jwks.json"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
            .andExpect(jsonPath("$.keys[0].d").doesNotExist()); // nunca expone la clave privada
    }
}
