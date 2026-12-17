package cl.vialunexa.reservas;

import static cl.vialunexa.reservas.ReservasApiTests.como;
import static cl.vialunexa.reservas.ReservasApiTests.reserva;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import cl.vialunexa.reservas.clientes.Clientes.CatalogoClient;
import cl.vialunexa.reservas.clientes.Clientes.FlotaClient;
import cl.vialunexa.reservas.clientes.Clientes.Habilitacion;
import cl.vialunexa.reservas.clientes.Clientes.Tarifa;
import cl.vialunexa.reservas.clientes.Clientes.TipoServicio;

/** F03 consulta por código (CP-CLI-06) y F09 reemplazo de emergencia */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=Oracle;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SeguimientoYReemplazoTests {

    @Autowired WebApplicationContext ctx;
    @MockitoBean CatalogoClient catalogo;
    @MockitoBean FlotaClient flota;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        when(catalogo.tarifaVigente("vehiculo")).thenReturn(new Tarifa(1L, "vehiculo", 10_000, 750, 6_000));
        when(catalogo.servicios()).thenReturn(List.of(new TipoServicio(1L, "Horas médicas")));
        when(flota.habilitacion(anyLong(), any(), anyString())).thenReturn(new Habilitacion(8L, true, 5L, true, true, null));
    }

    /** Crea una reserva del cliente 3; devuelve {id, codigo} */
    String[] crear(String hora) throws Exception {
        String res = mvc.perform(post("/api/reservas").with(como("cliente", 3)).contentType(MediaType.APPLICATION_JSON)
                .content(reserva(hora, "ida", 26, 0)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] { JsonPath.read(res, "$.id").toString(), JsonPath.read(res, "$.codigo") };
    }

    void asignar(String id, long conductor, long vehiculo, String motivo, int esperado) throws Exception {
        String body = "{\"conductorId\":" + conductor + ",\"vehiculoId\":" + vehiculo
            + (motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"") + "}";
        mvc.perform(post("/api/reservas/" + id + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().is(esperado));
    }

    @Test
    void consultaPorCodigoSoloParaQuienCorresponde() throws Exception {
        String[] r = crear("10:00");
        // válido (sin importar mayúsculas ni espacios): muestra estado y detalle
        mvc.perform(get("/api/reservas/codigo/ " + r[1].toLowerCase() + " ").with(como("cliente", 3)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.codigo").value(r[1]))
            .andExpect(jsonPath("$.estado").value("Pendiente"))
            .andExpect(jsonPath("$.destino").value("Clínica Alemana, Vitacura"));
        // inexistente
        mvc.perform(get("/api/reservas/codigo/RC-NOEXIST").with(como("cliente", 3)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Reserva no encontrada."));
        // de otro cliente: igual que si no existiera
        mvc.perform(get("/api/reservas/codigo/" + r[1]).with(como("cliente", 4)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Reserva no encontrada."));
        mvc.perform(get("/api/reservas/codigo/" + r[1]).with(como("admin", 1))).andExpect(status().isOk());
        // el conductor solo si la tiene asignada
        when(flota.miConductorId(anyString())).thenReturn(8L);
        mvc.perform(get("/api/reservas/codigo/" + r[1]).with(como("conductor", 2))).andExpect(status().isNotFound());
        asignar(r[0], 8, 5, null, 200);
        mvc.perform(get("/api/reservas/codigo/" + r[1]).with(como("conductor", 2)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Confirmada"));
        mvc.perform(get("/api/reservas/codigo/" + r[1])).andExpect(status().isUnauthorized());
    }

    @Test
    void reemplazoDeEmergenciaConElViajeEnCurso() throws Exception {
        String[] r = crear("10:00");
        String[] otro = crear("10:30"); // se cruza con r: ocupa al conductor 7
        when(flota.miConductorId(anyString())).thenReturn(8L);
        asignar(r[0], 8, 5, null, 200);
        asignar(otro[0], 7, 6, null, 200);
        mvc.perform(patch("/api/servicios-asignados/" + r[0] + "/estado").with(como("conductor", 2))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"En curso\"}")).andExpect(jsonPath("$.estado").value("En curso"));

        // sin motivo no se permite; el mismo conductor tampoco; uno ocupado en ese horario tampoco
        asignar(r[0], 9, 4, null, 400);
        asignar(r[0], 8, 5, "Falla mecánica", 409);
        asignar(r[0], 7, 6, "Falla mecánica", 409);
        // reemplazante no habilitado
        when(flota.habilitacion(eq(10L), any(), anyString()))
            .thenReturn(new Habilitacion(10L, false, 4L, true, false, "El conductor está desactivado."));
        asignar(r[0], 10, 4, "Falla mecánica", 409);

        // reemplazo válido: sigue En curso, con el nuevo conductor y el registro del cambio
        mvc.perform(post("/api/reservas/" + r[0] + "/asignacion").with(como("admin", 1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"conductorId\":9,\"vehiculoId\":4,\"motivo\":\"Falla mecánica en ruta\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("En curso"))
            .andExpect(jsonPath("$.asignacion.conductorId").value(9))
            .andExpect(jsonPath("$.reasignaciones.length()").value(1))
            .andExpect(jsonPath("$.reasignaciones[0].conductorAnterior").value(8))
            .andExpect(jsonPath("$.reasignaciones[0].vehiculoAnterior").value(5))
            .andExpect(jsonPath("$.reasignaciones[0].conductorNuevo").value(9))
            .andExpect(jsonPath("$.reasignaciones[0].estadoReserva").value("En curso"))
            .andExpect(jsonPath("$.reasignaciones[0].motivo").value("Falla mecánica en ruta"));

        // el conductor anterior ya no lo tiene, pero cuenta en su historial; el nuevo lo finaliza
        mvc.perform(get("/api/servicios-asignados").with(como("conductor", 2))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/reservas/activas?conductor=8").with(como("admin", 1)))
            .andExpect(jsonPath("$.codigos.length()").value(0)).andExpect(jsonPath("$.total").value(1));
        when(flota.miConductorId(anyString())).thenReturn(9L);
        mvc.perform(patch("/api/servicios-asignados/" + r[0] + "/estado").with(como("conductor", 22))
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"Finalizada\"}")).andExpect(jsonPath("$.estado").value("Finalizada"));
        // un viaje finalizado ya no se reasigna
        asignar(r[0], 8, 5, "Otro motivo", 409);
        // el cliente ve el cambio en su reserva
        mvc.perform(get("/api/reservas/" + r[0]).with(como("cliente", 3)))
            .andExpect(jsonPath("$.reasignaciones[0].motivo").value("Falla mecánica en ruta"));
    }
}
