package cl.vialunexa.flota;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import cl.vialunexa.flota.clientes.ReservasClient;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=Oracle;DB_CLOSE_DELAY=-1",
    "app.archivos.dir=target/archivos-prueba" })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class FlotaApiTests {

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ReservasClient reservas;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
    }

    static RequestPostProcessor conductor(long usuarioId) {
        return jwt().jwt(j -> j.subject(String.valueOf(usuarioId)).claim("rol", "conductor"))
            .authorities(new SimpleGrantedAuthority("ROLE_conductor"));
    }

    static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("1").claim("rol", "admin")).authorities(new SimpleGrantedAuthority("ROLE_admin"));
    }

    static final MockMultipartFile FOTO = new MockMultipartFile("archivo", "licencia.jpg", "image/jpeg", new byte[] { 1, 2, 3, 4 });

    /** Ficha + vehículo + licencia + permiso del conductor; devuelve {conductorId, vehiculoId, licenciaId, permisoId} */
    long[] registrarConductorCompleto(long usuarioId, String patente) throws Exception {
        String c = mvc.perform(put("/api/conductores/me").with(conductor(usuarioId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Pedro Soto Díaz\",\"telefono\":\"+56 9 2222 2222\",\"claseLicencia\":\"A2\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.licencia.estado").value("Sin documento"))
            .andReturn().getResponse().getContentAsString();
        String v = mvc.perform(put("/api/vehiculos/me").with(conductor(usuarioId)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"marcaModelo\":\"Hyundai Tucson\",\"patente\":\"" + patente + "\",\"anio\":2022,\"capacidad\":4}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.patente").value(patente.toUpperCase().replaceAll("[^A-Z0-9]", "")))
            .andReturn().getResponse().getContentAsString();
        String lic = mvc.perform(multipart("/api/documentos").file(FOTO).param("tipo", "licencia_conducir").with(conductor(usuarioId)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("Pendiente"))
            .andReturn().getResponse().getContentAsString();
        String per = mvc.perform(multipart("/api/documentos").file(FOTO).param("tipo", "permiso_circulacion").with(conductor(usuarioId)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return new long[] { ((Number) JsonPath.read(c, "$.id")).longValue(), ((Number) JsonPath.read(v, "$.id")).longValue(),
            ((Number) JsonPath.read(lic, "$.id")).longValue(), ((Number) JsonPath.read(per, "$.id")).longValue() };
    }

    @Test
    void conductorQuedaHabilitadoSoloConLicenciaYPermisoAprobados() throws Exception {
        long[] ids = registrarConductorCompleto(10, "pk-rt52");
        String url = "/api/conductores/" + ids[0] + "/habilitacion?vehiculo=" + ids[1];

        mvc.perform(get(url).with(admin()))
            .andExpect(jsonPath("$.habilitado").value(false))
            .andExpect(jsonPath("$.motivo").value("La licencia de conducir del conductor no está aprobada."));

        mvc.perform(get("/api/documentos/pendientes").with(admin())).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(patch("/api/documentos/" + ids[2] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aprobado\":true}")).andExpect(jsonPath("$.estado").value("Aprobado"));

        mvc.perform(get(url).with(admin()))
            .andExpect(jsonPath("$.conductorHabilitado").value(true))
            .andExpect(jsonPath("$.vehiculoHabilitado").value(false))
            .andExpect(jsonPath("$.habilitado").value(false));

        mvc.perform(patch("/api/documentos/" + ids[3] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aprobado\":true}"));
        mvc.perform(get(url).with(admin())).andExpect(jsonPath("$.habilitado").value(true));
    }

    @Test
    void rechazarExigeMotivoYElConductorLoVe() throws Exception {
        long[] ids = registrarConductorCompleto(11, "LXCV21");
        mvc.perform(patch("/api/documentos/" + ids[2] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aprobado\":false}")).andExpect(status().isBadRequest());
        mvc.perform(patch("/api/documentos/" + ids[2] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aprobado\":false,\"nota\":\"La foto está borrosa\"}")).andExpect(jsonPath("$.estado").value("Rechazado"));
        mvc.perform(get("/api/conductores/me").with(conductor(11)))
            .andExpect(jsonPath("$.licencia.estado").value("Rechazado"))
            .andExpect(jsonPath("$.licencia.nota").value("La foto está borrosa"));
    }

    @Test
    void cambiarLaPatenteDevuelveElPermisoARevision() throws Exception {
        long[] ids = registrarConductorCompleto(12, "ABCD12");
        mvc.perform(patch("/api/documentos/" + ids[3] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"aprobado\":true}"));
        mvc.perform(put("/api/vehiculos/me").with(conductor(12)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"marcaModelo\":\"Hyundai Tucson\",\"patente\":\"WXYZ98\",\"anio\":2022}"))
            .andExpect(jsonPath("$.permiso.estado").value("Pendiente"));
    }

    @Test
    void patenteDuplicadaYAccesosAjenosSeRechazan() throws Exception {
        long[] ids = registrarConductorCompleto(13, "ZZZZ11");
        mvc.perform(put("/api/conductores/me").with(conductor(14)).contentType(MediaType.APPLICATION_JSON)
            .content("{\"nombre\":\"Ana Muñoz Rojas\",\"telefono\":\"+56 9 4444 4444\",\"claseLicencia\":\"B\"}"));
        mvc.perform(put("/api/vehiculos/me").with(conductor(14)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"marcaModelo\":\"Kia Rio\",\"patente\":\"ZZZZ11\",\"anio\":2020}"))
            .andExpect(status().isConflict());
        // otro conductor no puede ver la habilitación ni el archivo de Pedro
        mvc.perform(get("/api/conductores/" + ids[0] + "/habilitacion").with(conductor(14))).andExpect(status().isForbidden());
        mvc.perform(get("/api/documentos/" + ids[2] + "/archivo").with(conductor(14))).andExpect(status().isForbidden());
        // el dueño y el administrador sí
        mvc.perform(get("/api/documentos/" + ids[2] + "/archivo").with(conductor(13)))
            .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"))
            .andExpect(content().bytes(FOTO.getBytes()));
        // un cliente no puede listar la flota
        mvc.perform(get("/api/conductores").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_cliente"))))
            .andExpect(status().isForbidden());
        // pero sí ve los datos públicos del conductor asignado, sin teléfono ni documentos
        mvc.perform(get("/api/conductores/" + ids[0] + "/resumen?vehiculo=" + ids[1])
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_cliente"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nombre").value("Pedro Soto Díaz"))
            .andExpect(jsonPath("$.vehiculo.patente").value("ZZZZ11"))
            .andExpect(jsonPath("$.telefono").doesNotExist())
            .andExpect(jsonPath("$.licencia").doesNotExist());
    }

    @Test
    void desactivarEsLaAccionPrincipalYSeBloqueaConViajesActivos() throws Exception {
        long[] ids = registrarConductorCompleto(16, "LBTR12");
        String habilitacion = "/api/conductores/" + ids[0] + "/habilitacion?vehiculo=" + ids[1];
        mvc.perform(patch("/api/documentos/" + ids[2] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobado\":true}"));
        mvc.perform(patch("/api/documentos/" + ids[3] + "/revision").with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobado\":true}"));
        mvc.perform(get(habilitacion).with(admin())).andExpect(jsonPath("$.habilitado").value(true));

        String conductorUrl = "/api/conductores/" + ids[0] + "/activo";
        String vehiculoUrl = "/api/vehiculos/" + ids[1] + "/activo";
        // solo el administrador; el cuerpo es obligatorio
        mvc.perform(patch(conductorUrl).with(conductor(16)).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
            .andExpect(status().isForbidden());
        mvc.perform(patch(conductorUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());

        // con viajes pendientes o en curso no se puede desactivar
        when(reservas.viajes(eq(ids[0]), isNull(), anyString())).thenReturn(new ReservasClient.Viajes(List.of("RC-AAA1111"), 3));
        when(reservas.viajes(isNull(), eq(ids[1]), anyString())).thenReturn(new ReservasClient.Viajes(List.of("RC-AAA1111"), 3));
        mvc.perform(patch(conductorUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(containsString("RC-AAA1111")));
        mvc.perform(patch(vehiculoUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
            .andExpect(status().isConflict());

        // terminados esos viajes, se desactiva y deja de estar habilitado (con el motivo correcto)
        when(reservas.viajes(eq(ids[0]), isNull(), anyString())).thenReturn(new ReservasClient.Viajes(List.of(), 3));
        when(reservas.viajes(isNull(), eq(ids[1]), anyString())).thenReturn(new ReservasClient.Viajes(List.of(), 3));
        mvc.perform(patch(vehiculoUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        mvc.perform(get(habilitacion).with(admin()))
            .andExpect(jsonPath("$.habilitado").value(false))
            .andExpect(jsonPath("$.motivo").value("El vehículo está desactivado."));
        mvc.perform(patch(conductorUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        mvc.perform(get(habilitacion).with(admin())).andExpect(jsonPath("$.motivo").value("El conductor está desactivado."));

        // con historial no se puede eliminar: se sugiere desactivar
        mvc.perform(delete("/api/conductores/" + ids[0]).with(admin()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(containsString("Desactívalo")));

        // reactivar no tiene restricciones y vuelve a quedar habilitado
        mvc.perform(patch(conductorUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}"))
            .andExpect(jsonPath("$.activo").value(true));
        mvc.perform(patch(vehiculoUrl).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}"))
            .andExpect(jsonPath("$.activo").value(true));
        mvc.perform(get(habilitacion).with(admin())).andExpect(jsonPath("$.habilitado").value(true));
        mvc.perform(patch("/api/conductores/999/activo").with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void elAdminEliminaAlConductorSoloSiNuncaTuvoViajes() throws Exception {
        long[] ids = registrarConductorCompleto(15, "KJRT45");
        String url = "/api/conductores/" + ids[0];
        assertEquals(2, jdbc.queryForObject("select count(*) from archivo", Integer.class));

        // solo el administrador puede eliminar
        mvc.perform(delete(url).with(conductor(15))).andExpect(status().isForbidden());

        // con viajes pendientes o en curso se rechaza y se indica cuáles
        when(reservas.viajes(eq(ids[0]), isNull(), anyString())).thenReturn(new ReservasClient.Viajes(List.of("RC-AAA1111", "RC-BBB2222"), 2));
        mvc.perform(delete(url).with(admin()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(containsString("RC-AAA1111, RC-BBB2222")));
        mvc.perform(get("/api/conductores").with(admin())).andExpect(jsonPath("$.length()").value(1));

        // sin ningún viaje: se borran la ficha, el vehículo, los documentos y sus archivos
        when(reservas.viajes(eq(ids[0]), isNull(), anyString())).thenReturn(new ReservasClient.Viajes(List.of(), 0));
        mvc.perform(delete(url).with(admin())).andExpect(status().isNoContent());
        mvc.perform(get("/api/conductores").with(admin())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/vehiculos").with(admin())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/documentos/" + ids[2] + "/archivo").with(admin())).andExpect(status().isNotFound());
        assertEquals(0, jdbc.queryForObject("select count(*) from archivo", Integer.class));
        // el usuario ya no tiene ficha (podría registrarse de nuevo) y eliminar otra vez da 404
        mvc.perform(get("/api/conductores/me").with(conductor(15))).andExpect(status().isNotFound());
        mvc.perform(delete(url).with(admin())).andExpect(status().isNotFound());
    }

    static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1, 2 };

    @Test
    void fotosDelConductorYDelVehiculo() throws Exception {
        long[] ids = registrarConductorCompleto(17, "MFTR33");
        assertEquals(2, jdbc.queryForObject("select count(*) from archivo", Integer.class));
        mvc.perform(get("/api/vehiculos/" + ids[1] + "/foto").with(admin())).andExpect(status().isNotFound());

        // tipo no permitido y acceso de otro rol
        mvc.perform(multipart(HttpMethod.PUT, "/api/conductores/me/foto")
                .file(new MockMultipartFile("archivo", "cv.pdf", "application/pdf", new byte[] { 1 })).with(conductor(17)))
            .andExpect(status().isBadRequest());
        mvc.perform(multipart(HttpMethod.PUT, "/api/conductores/me/foto")
                .file(new MockMultipartFile("archivo", "yo.png", "image/png", PNG)).with(admin()))
            .andExpect(status().isForbidden());

        // el conductor sube su foto y la de su vehículo
        String r1 = mvc.perform(multipart(HttpMethod.PUT, "/api/conductores/me/foto")
                .file(new MockMultipartFile("archivo", "yo.png", "image/png", PNG)).with(conductor(17)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.foto").value(org.hamcrest.Matchers.startsWith("/api/conductores/" + ids[0] + "/foto?v=")))
            .andReturn().getResponse().getContentAsString();
        mvc.perform(multipart(HttpMethod.PUT, "/api/vehiculos/me/foto")
                .file(new MockMultipartFile("archivo", "auto.jpg", "image/jpeg", new byte[] { (byte) 0xFF, (byte) 0xD8, 1 })).with(conductor(17)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.vehiculos[0].foto").value(org.hamcrest.Matchers.startsWith("/api/vehiculos/" + ids[1] + "/foto?v=")));
        assertEquals(4, jdbc.queryForObject("select count(*) from archivo", Integer.class));

        // cualquier usuario conectado la ve (como el nombre y la patente); sin sesión, no
        RequestPostProcessor cliente = jwt().jwt(j -> j.subject("3").claim("rol", "cliente")).authorities(new SimpleGrantedAuthority("ROLE_cliente"));
        mvc.perform(get("/api/conductores/" + ids[0] + "/foto").with(cliente))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"))
            .andExpect(content().bytes(PNG));
        mvc.perform(get("/api/vehiculos/" + ids[1] + "/foto").with(cliente)).andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/api/conductores/" + ids[0] + "/foto")).andExpect(status().isUnauthorized());

        // reemplazar: cambia la versión de la ruta y la foto anterior se borra
        String r2 = mvc.perform(multipart(HttpMethod.PUT, "/api/conductores/me/foto")
                .file(new MockMultipartFile("archivo", "yo2.png", "image/png", new byte[] { (byte) 0x89, 'P', 'N', 'G', 9 })).with(conductor(17)))
            .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertNotEquals((String) JsonPath.read(r1, "$.foto"), (String) JsonPath.read(r2, "$.foto"));
        assertEquals(4, jdbc.queryForObject("select count(*) from archivo", Integer.class));
        // el resumen que ve el cliente también trae las fotos
        mvc.perform(get("/api/conductores/" + ids[0] + "/resumen?vehiculo=" + ids[1]).with(cliente))
            .andExpect(jsonPath("$.foto").exists()).andExpect(jsonPath("$.vehiculo.foto").exists());

        // al eliminar al conductor (sin viajes) se borran también sus fotos
        when(reservas.viajes(eq(ids[0]), isNull(), anyString())).thenReturn(new ReservasClient.Viajes(List.of(), 0));
        mvc.perform(delete("/api/conductores/" + ids[0]).with(admin())).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("select count(*) from archivo", Integer.class));
    }
}
