package cl.vialunexa.reservas;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import cl.vialunexa.reservas.clientes.Clientes.CatalogoClient;
import cl.vialunexa.reservas.clientes.Clientes.FlotaClient;
import cl.vialunexa.reservas.clientes.Clientes.Habilitacion;
import cl.vialunexa.reservas.clientes.Clientes.Tarifa;
import cl.vialunexa.reservas.clientes.Clientes.TipoServicio;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=Oracle;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReservasApiTests {

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean CatalogoClient catalogo;
    @MockitoBean FlotaClient flota;
    MockMvc mvc;

    static final String MANANA = LocalDate.now(ZoneId.of("America/Santiago")).plusDays(1).toString();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        when(catalogo.tarifaVigente("vehiculo")).thenReturn(new Tarifa(1L, "vehiculo", 10_000, 750, 6_000));
        when(catalogo.tarifaVigente("conductor")).thenReturn(new Tarifa(2L, "conductor", 15_000, 500, 6_000));
        when(catalogo.servicios()).thenReturn(List.of(new TipoServicio(1L, "Horas médicas"), new TipoServicio(7L, "Aeropuerto")));
    }

    static RequestPostProcessor como(String rol, long id) {
        return jwt().jwt(j -> j.subject(String.valueOf(id)).claim("rol", rol).claim("nombre", "Usuario " + id)
                .claim("telefono", "+56 9 0000 000" + id).tokenValue("token-" + rol + "-" + id))
            .authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    static String reserva(String hora, String trayecto, int km, int espera) {
        return """
            {"tipoServicioId":1,"modalidad":"vehiculo","fecha":"%s","hora":"%s","origen":"Juan de Dios Malebrán 3636, Puente Alto",
             "destino":"Clínica Alemana, Vitacura","trayecto":"%s","km":%d,"minutosEspera":%d,"pasajeros":1,
             "contactoNombre":"María González","contactoTelefono":"+56 9 3333 3333","contactoEmail":"cliente@vialunexa.cl"}
            """.formatted(MANANA, hora, trayecto, km, espera);
    }

    long crear(String hora) throws Exception {
        String res = mvc.perform(post("/api/reservas").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON)
                .content(reserva(hora, "ida", 26, 0)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(res, "$.id")).longValue();
    }

    @Test
    void cotizacionPublicaConLaMismaFormulaDelPrototipo() throws Exception {
        mvc.perform(post("/api/cotizaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"modalidad\":\"vehiculo\",\"trayecto\":\"ida\",\"km\":26,\"minutosEspera\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(29_500));
        mvc.perform(post("/api/cotizaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"modalidad\":\"vehiculo\",\"trayecto\":\"vuelta\",\"km\":26,\"minutosEspera\":60}"))
            .andExpect(jsonPath("$.kmTotal").value(52)).andExpect(jsonPath("$.total").value(55_000));
    }

    @Test
    void elClienteCreaSuReservaYElServidorRecalculaElPrecio() throws Exception {
        mvc.perform(post("/api/reservas").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON)
                .content(reserva("10:30", "vuelta", 26, 60)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.estado").value("Pendiente"))
            .andExpect(jsonPath("$.precio").value(55_000))
            .andExpect(jsonPath("$.codigo").value(org.hamcrest.Matchers.matchesPattern("RC-[A-Z0-9]{7}")));
        mvc.perform(get("/api/reservas").with(como("cliente", 3))).andExpect(jsonPath("$.length()").value(1));
        // otro cliente no ve reservas ajenas
        mvc.perform(get("/api/reservas").with(como("cliente", 4))).andExpect(jsonPath("$.length()").value(0));
        // CP-INT-03 (modificado): no se envían correos; el aviso queda registrado como Simulado
        org.junit.jupiter.api.Assertions.assertEquals(List.of(java.util.Map.of("TIPO", "solicitud_recibida", "DESTINATARIO", "cliente@vialunexa.cl", "ESTADO_ENVIO", "Simulado")),
            jdbc.queryForList("select tipo, destinatario, estado_envio from notificacion"));
    }

    @Test
    void reglasDeCreacion() throws Exception {
        String pasada = reserva("10:30", "ida", 26, 0).replace(MANANA, "2020-01-01");
        mvc.perform(post("/api/reservas").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON).content(pasada))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/reservas").with(como("conductor", 2)).contentType(MediaType.APPLICATION_JSON)
                .content(reserva("10:30", "ida", 26, 0)))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/reservas").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON)
                .content(reserva("10:30", "ida", 26, 0).replace("\"tipoServicioId\":1", "\"tipoServicioId\":99")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/reservas").contentType(MediaType.APPLICATION_JSON).content(reserva("10:30", "ida", 26, 0)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void asignacionValidaHabilitacionEnFlotaYTraslapeDeHorario() throws Exception {
        long r1 = crear("10:00");
        long r2 = crear("10:30"); // se cruza con r1 (el viaje dura al menos 60 min)
        long r3 = crear("15:00"); // no se cruza

        when(flota.habilitacion(eq(9L), any(), anyString()))
            .thenReturn(new Habilitacion(9L, false, 5L, true, false, "La licencia de conducir del conductor no está aprobada."));
        mvc.perform(post("/api/reservas/" + r1 + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":9,\"vehiculoId\":5}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("La licencia de conducir del conductor no está aprobada."));

        when(flota.habilitacion(eq(8L), any(), anyString())).thenReturn(new Habilitacion(8L, true, 5L, true, true, null));
        mvc.perform(post("/api/reservas/" + r1 + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":8,\"vehiculoId\":5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("Confirmada"))
            .andExpect(jsonPath("$.asignacion.conductorId").value(8));
        mvc.perform(post("/api/reservas/" + r2 + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":8,\"vehiculoId\":6}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("El conductor ya tiene un viaje en ese horario."));
        mvc.perform(post("/api/reservas/" + r3 + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":8,\"vehiculoId\":5}"))
            .andExpect(status().isOk());
        // flota-service pregunta antes de eliminar al conductor: tiene 2 viajes activos
        mvc.perform(get("/api/reservas/activas?conductor=8").with(como("admin", 1)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.codigos.length()").value(2))
            .andExpect(jsonPath("$.total").value(2));
        // y lo mismo por vehículo (antes de desactivarlo)
        mvc.perform(get("/api/reservas/activas?vehiculo=5").with(como("admin", 1)))
            .andExpect(jsonPath("$.codigos.length()").value(2));
        mvc.perform(get("/api/reservas/activas").with(como("admin", 1))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reservas/activas?conductor=8").with(como("cliente", 3))).andExpect(status().isForbidden());
        // solo el administrador asigna
        mvc.perform(post("/api/reservas/" + r2 + "/asignacion").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":8,\"vehiculoId\":5}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void elConductorAvanzaSuViajeYElClientePuedeCancelarOtro() throws Exception {
        long r1 = crear("10:00");
        long r2 = crear("18:00");
        when(flota.habilitacion(anyLong(), any(), anyString())).thenReturn(new Habilitacion(8L, true, 5L, true, true, null));
        when(flota.miConductorId(anyString())).thenReturn(8L);
        mvc.perform(post("/api/reservas/" + r1 + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
            .content("{\"conductorId\":8,\"vehiculoId\":5}"));

        mvc.perform(get("/api/servicios-asignados").with(como("conductor", 2))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(patch("/api/servicios-asignados/" + r1 + "/estado").with(como("conductor", 2))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"Finalizada\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/servicios-asignados/" + r1 + "/estado").with(como("conductor", 2))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"En curso\"}")).andExpect(jsonPath("$.estado").value("En curso"));
        mvc.perform(patch("/api/servicios-asignados/" + r1 + "/estado").with(como("conductor", 2))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"Finalizada\"}")).andExpect(jsonPath("$.estado").value("Finalizada"));
        // un viaje finalizado ya no está activo, pero sigue en el historial (no se elimina: se desactiva)
        mvc.perform(get("/api/reservas/activas?conductor=8").with(como("admin", 1)))
            .andExpect(jsonPath("$.codigos.length()").value(0))
            .andExpect(jsonPath("$.total").value(1));

        mvc.perform(patch("/api/reservas/" + r2 + "/estado").with(como("cliente", 3))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"Cancelada\"}")).andExpect(jsonPath("$.estado").value("Cancelada"));
        mvc.perform(patch("/api/reservas/" + r1 + "/estado").with(como("cliente", 3))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"Cancelada\"}")).andExpect(status().isForbidden());
    }

    @Test
    void soporteSoloSobreViajesPropiosYElAdminResponde() throws Exception {
        long r1 = crear("10:00");
        String ticket = """
            {"reservaId":%d,"categoria":"Olvidé una pertenencia en el vehículo","urgente":true,
             "mensaje":"Dejé mi chaqueta en el asiento trasero.","extraLabel":"Describe el objeto","extra":"Chaqueta azul"}
            """.formatted(r1);
        mvc.perform(post("/api/soporte").with(como("cliente", 4)).contentType(MediaType.APPLICATION_JSON).content(ticket))
            .andExpect(status().isForbidden());
        String res = mvc.perform(post("/api/soporte").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON).content(ticket))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("Abierto"))
            .andExpect(jsonPath("$.autorNombre").value("Usuario 3")).andExpect(jsonPath("$.autorTelefono").value("+56 9 0000 0003"))
            .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(res, "$.id")).longValue();
        mvc.perform(patch("/api/soporte/" + id).with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"Resuelto\",\"respuesta\":\"La encontramos; te contactaremos para devolverla.\"}"))
            .andExpect(jsonPath("$.estado").value("Resuelto"));
        mvc.perform(get("/api/soporte").with(como("cliente", 3))).andExpect(jsonPath("$[0].respuesta").exists());
    }
}
