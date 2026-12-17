package cl.vialunexa.flota.flota;

import java.util.List;
import java.util.Objects;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.flota.flota.FlotaDtos.ConductorRequest;
import cl.vialunexa.flota.flota.FlotaDtos.ConductorResponse;
import cl.vialunexa.flota.flota.FlotaDtos.DocumentoResponse;
import cl.vialunexa.flota.flota.FlotaDtos.Habilitacion;
import cl.vialunexa.flota.flota.FlotaDtos.RevisionRequest;
import cl.vialunexa.flota.flota.FlotaDtos.VehiculoRequest;
import cl.vialunexa.flota.flota.FlotaDtos.VehiculoResponse;
import jakarta.validation.Valid;

/** Permisos por rol en SecurityConfig; aquí se valida además que cada conductor vea solo lo suyo */
@RestController
public class FlotaController {

    private final FlotaService flota;

    public FlotaController(FlotaService flota) {
        this.flota = flota;
    }

    private static long usuario(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    private static boolean esAdmin(Jwt jwt) {
        return "admin".equals(jwt.getClaimAsString("rol"));
    }

    // conductor -------------------------------------------------------------

    @GetMapping("/api/conductores/me")
    public ConductorResponse miFicha(@AuthenticationPrincipal Jwt jwt) {
        return flota.miFicha(usuario(jwt));
    }

    @PutMapping("/api/conductores/me")
    public ConductorResponse guardarMiFicha(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ConductorRequest r) {
        return flota.guardarMiFicha(usuario(jwt), r);
    }

    @PutMapping("/api/vehiculos/me")
    public VehiculoResponse guardarMiVehiculo(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VehiculoRequest r) {
        return flota.guardarMiVehiculo(usuario(jwt), r);
    }

    @PostMapping(value = "/api/documentos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentoResponse subir(@AuthenticationPrincipal Jwt jwt, @RequestParam String tipo,
        @RequestPart MultipartFile archivo) {
        return flota.subirDocumento(usuario(jwt), tipo, archivo);
    }

    // administrador ---------------------------------------------------------

    /** El conductor sube su foto (CP-CON-02) */
    @PutMapping(value = "/api/conductores/me/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ConductorResponse miFoto(@AuthenticationPrincipal Jwt jwt, @RequestPart MultipartFile archivo) {
        return flota.subirFoto(usuario(jwt), false, archivo);
    }

    /** El conductor sube la foto de su vehículo */
    @PutMapping(value = "/api/vehiculos/me/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ConductorResponse fotoMiVehiculo(@AuthenticationPrincipal Jwt jwt, @RequestPart MultipartFile archivo) {
        return flota.subirFoto(usuario(jwt), true, archivo);
    }

    @GetMapping("/api/conductores/{id}/foto")
    public ResponseEntity<byte[]> fotoConductor(@PathVariable long id) {
        return imagen(flota.foto(false, id));
    }

    @GetMapping("/api/vehiculos/{id}/foto")
    public ResponseEntity<byte[]> fotoVehiculo(@PathVariable long id) {
        return imagen(flota.foto(true, id));
    }

    /** La ruta lleva la versión (?v=), así que el navegador puede guardarla en caché */
    private static ResponseEntity<byte[]> imagen(FlotaService.Archivo a) {
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(a.mimeType()))
            .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePrivate())
            .body(a.datos());
    }

    @GetMapping("/api/conductores")
    public List<ConductorResponse> conductores() {
        return flota.listar();
    }

    /** Solo administrador (ver SecurityConfig). 409 si el conductor tiene viajes (activos o en su historial). */
    @DeleteMapping("/api/conductores/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarConductor(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        flota.eliminarConductor(id, jwt.getTokenValue());
    }

    /** Solo administrador. Desactivar es la acción principal; 409 si tiene viajes pendientes o en curso. */
    @PatchMapping("/api/conductores/{id}/activo")
    public ConductorResponse activoConductor(@PathVariable long id, @Valid @RequestBody FlotaDtos.ActivoRequest r,
                                             @AuthenticationPrincipal Jwt jwt) {
        return flota.cambiarActivoConductor(id, r.activo(), jwt.getTokenValue());
    }

    @PatchMapping("/api/vehiculos/{id}/activo")
    public VehiculoResponse activoVehiculo(@PathVariable long id, @Valid @RequestBody FlotaDtos.ActivoRequest r,
                                           @AuthenticationPrincipal Jwt jwt) {
        return flota.cambiarActivoVehiculo(id, r.activo(), jwt.getTokenValue());
    }

    @GetMapping("/api/vehiculos")
    public List<VehiculoResponse> vehiculos() {
        return flota.listarVehiculos();
    }

    @GetMapping("/api/documentos/pendientes")
    public List<DocumentoResponse> pendientes() {
        return flota.pendientes();
    }

    @PatchMapping("/api/documentos/{id}/revision")
    public DocumentoResponse revisar(@PathVariable long id, @Valid @RequestBody RevisionRequest r,
        @AuthenticationPrincipal Jwt jwt) {
        return flota.revisar(id, r.aprobado(), r.nota(), usuario(jwt));
    }

    // compartidos -----------------------------------------------------------

    @GetMapping("/api/documentos/{id}/archivo")
    public ResponseEntity<byte[]> archivo(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        FlotaService.Archivo a = flota.archivo(id, usuario(jwt), esAdmin(jwt));
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(a.mimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(a.nombre()).build().toString())
            .body(a.datos());
    }

    /** Conductor y vehículo asignados, en versión pública: lo usa el cliente para ver quién lo traslada */
    @GetMapping("/api/conductores/{id}/resumen")
    public FlotaDtos.ResumenConductor resumen(@PathVariable long id, @RequestParam(required = false) Long vehiculo) {
        return flota.resumen(id, vehiculo);
    }

    /** Lo consulta reservas-service al asignar (con el token del admin) o al iniciar un viaje (del conductor) */
    @GetMapping("/api/conductores/{id}/habilitacion")
    public Habilitacion habilitacion(@PathVariable long id, @RequestParam(required = false) Long vehiculo,
        @AuthenticationPrincipal Jwt jwt) {
        if (!esAdmin(jwt) && !Objects.equals(flota.conductorIdDe(usuario(jwt)), id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes consultar tu propia habilitación.");
        }
        return flota.habilitacion(id, vehiculo);
    }
}
