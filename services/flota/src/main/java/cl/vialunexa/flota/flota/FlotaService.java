package cl.vialunexa.flota.flota;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import cl.vialunexa.flota.archivos.ArchivoStorage;
import cl.vialunexa.flota.clientes.ReservasClient;
import cl.vialunexa.flota.flota.FlotaDtos.ConductorRequest;
import cl.vialunexa.flota.flota.FlotaDtos.ConductorResponse;
import cl.vialunexa.flota.flota.FlotaDtos.DocumentoResponse;
import cl.vialunexa.flota.flota.FlotaDtos.EstadoDocumento;
import cl.vialunexa.flota.flota.FlotaDtos.Habilitacion;
import cl.vialunexa.flota.flota.FlotaDtos.VehiculoRequest;
import cl.vialunexa.flota.flota.FlotaDtos.VehiculoResponse;

@Service
public class FlotaService {

    private static final Map<String, String> EXTENSIONES = Map.of(
        "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "application/pdf", "pdf");

    private final ConductorRepository conductores;
    private final VehiculoRepository vehiculos;
    private final DocumentoRepository documentos;
    private final ArchivoStorage archivos;
    private final ReservasClient reservas;
    private final TransactionTemplate transaccion;

    public FlotaService(ConductorRepository conductores, VehiculoRepository vehiculos, DocumentoRepository documentos,
        ArchivoStorage archivos, ReservasClient reservas, PlatformTransactionManager tx) {
        this.conductores = conductores;
        this.vehiculos = vehiculos;
        this.documentos = documentos;
        this.archivos = archivos;
        this.reservas = reservas;
        this.transaccion = new TransactionTemplate(tx);
    }

    // ------------------------------------------------------------------ conductor

    @Transactional
    public ConductorResponse guardarMiFicha(long usuarioId, ConductorRequest r) {
        Conductor c = conductores.findByUsuarioId(usuarioId).orElseGet(() -> new Conductor(usuarioId));
        boolean cambioClase = c.getId() != null && !r.claseLicencia().equals(c.getClaseLicencia());
        c.actualizar(r.nombre().trim(), r.telefono().trim(), r.claseLicencia(), limpiar(r.descripcion()));
        c = conductores.save(c);
        if (cambioClase) {
            // la licencia aprobada correspondía a otra clase: vuelve a revisión
            licencia(c.getId()).ifPresent(Documento::volverARevision);
        }
        return respuesta(c);
    }

    @Transactional(readOnly = true)
    public ConductorResponse miFicha(long usuarioId) {
        return respuesta(fichaDe(usuarioId));
    }

    @Transactional(readOnly = true)
    public List<ConductorResponse> listar() {
        return conductores.findAll().stream().map(this::respuesta).toList();
    }

    /** Mensaje cuando hay viajes que aún no terminan: hay que cancelarlos o reasignarlos antes */
    private static ResponseStatusException conViajesActivos(String quien, List<String> activos, String accion) {
        boolean uno = activos.size() == 1;
        return new ResponseStatusException(HttpStatus.CONFLICT, quien + " tiene "
            + (uno ? "1 viaje pendiente o en curso (" : activos.size() + " viajes pendientes o en curso (")
            + String.join(", ", activos) + "). " + (uno ? "Cancélalo o asígnalo" : "Cancélalos o asígnalos")
            + " a otro conductor antes de " + accion + ".");
    }

    /**
     * El administrador desactiva (o vuelve a activar) a un conductor. Desactivado, no se le pueden asignar
     * viajes ni iniciar los que tenga; por eso no se permite desactivarlo con viajes pendientes o en curso.
     * Es la acción principal: conserva la ficha, los documentos y el historial de viajes.
     */
    public ConductorResponse cambiarActivoConductor(long conductorId, boolean activo, String token) {
        if (!activo) {
            existeConductor(conductorId);
            List<String> activos = reservas.viajes(conductorId, null, token).activos();
            if (!activos.isEmpty()) throw conViajesActivos("El conductor", activos, "desactivarlo");
        }
        return transaccion.execute(s -> {
            Conductor c = existeConductor(conductorId);
            c.setActivo(activo);
            return respuesta(conductores.save(c));
        });
    }

    /** Lo mismo para un vehículo: desactivado no se puede asignar */
    public VehiculoResponse cambiarActivoVehiculo(long vehiculoId, boolean activo, String token) {
        if (!activo) {
            existeVehiculo(vehiculoId);
            List<String> activos = reservas.viajes(null, vehiculoId, token).activos();
            if (!activos.isEmpty()) throw conViajesActivos("El vehículo", activos, "desactivarlo");
        }
        return transaccion.execute(s -> {
            Vehiculo v = existeVehiculo(vehiculoId);
            v.setActivo(activo);
            return respuesta(vehiculos.save(v));
        });
    }

    /**
     * Elimina físicamente al conductor con sus vehículos, documentos y archivos. Solo se permite si nunca
     * tuvo viajes (por ejemplo, un registro duplicado o de prueba); si tiene historial, se desactiva.
     * Las consultas a reservas-service se hacen fuera de la transacción para no retener una conexión.
     */
    public void eliminarConductor(long conductorId, String token) {
        existeConductor(conductorId);
        ReservasClient.Viajes viajes = reservas.viajes(conductorId, null, token);
        if (!viajes.activos().isEmpty()) throw conViajesActivos("El conductor", viajes.activos(), "eliminarlo");
        if (viajes.total() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El conductor tiene " + viajes.total()
                + (viajes.total() == 1 ? " viaje" : " viajes")
                + " en su historial. Desactívalo en lugar de eliminarlo para conservar ese historial.");
        }
        transaccion.executeWithoutResult(s -> {
            List<Long> idsVehiculos = vehiculos.findByConductorIdOrderById(conductorId).stream().map(Vehiculo::getId).toList();
            var docs = new ArrayList<>(documentos.findByConductorId(conductorId));
            if (!idsVehiculos.isEmpty()) {
                docs.addAll(documentos.findByVehiculoIdIn(idsVehiculos));
            }
            docs.forEach(d -> archivos.eliminar(d.getArchivoRef()));
            conductores.findById(conductorId).map(Conductor::getFotoRef).ifPresent(archivos::eliminar);
            vehiculos.findAllById(idsVehiculos).stream().map(Vehiculo::getFotoRef).filter(java.util.Objects::nonNull).forEach(archivos::eliminar);
            documentos.deleteAll(docs);
            vehiculos.deleteAllById(idsVehiculos);
            conductores.deleteById(conductorId);
        });
    }

    private Conductor existeConductor(long id) {
        return conductores.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El conductor no existe."));
    }

    private Vehiculo existeVehiculo(long id) {
        return vehiculos.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El vehículo no existe."));
    }

    // ------------------------------------------------------------------ vehículo

    @Transactional
    public VehiculoResponse guardarMiVehiculo(long usuarioId, VehiculoRequest r) {
        Conductor c = fichaDe(usuarioId);
        String patente = r.patente().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (!patente.matches("^([A-Z]{4}[0-9]{2}|[A-Z]{2}[0-9]{4})$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Patente no válida. Formatos: ABCD12 o AB1234.");
        }
        int maxAnio = Year.now().getValue() + 1;
        if (r.anio() < 1990 || r.anio() > maxAnio) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El año debe estar entre 1990 y " + maxAnio + ".");
        }
        // un vehículo por conductor (como en el prototipo)
        Vehiculo v = vehiculos.findByConductorIdOrderById(c.getId()).stream().findFirst()
            .orElseGet(() -> new Vehiculo(c.getId()));
        vehiculos.findByPatente(patente).filter(otro -> !otro.getId().equals(v.getId())).ifPresent(otro -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta patente ya está registrada.");
        });
        boolean cambioPatente = v.getId() != null && !patente.equals(v.getPatente());
        v.actualizar(r.marcaModelo().trim(), patente, r.anio(), r.capacidad() == null ? 4 : r.capacidad(),
            limpiar(r.descripcion()));
        try {
            Vehiculo guardado = vehiculos.saveAndFlush(v);
            if (cambioPatente) {
                permiso(guardado.getId()).ifPresent(Documento::volverARevision);
            }
            return respuesta(guardado);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta patente ya está registrada.");
        }
    }

    @Transactional(readOnly = true)
    public List<VehiculoResponse> listarVehiculos() {
        return vehiculos.findAll().stream().map(this::respuesta).toList();
    }

    // ------------------------------------------------------------------ documentos

    @Transactional
    public DocumentoResponse subirDocumento(long usuarioId, String tipo, MultipartFile archivo) {
        String mime = archivo.getContentType();
        if (archivo.isEmpty() || mime == null || !EXTENSIONES.containsKey(mime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Adjunta una foto (JPG, PNG o WEBP) o un PDF.");
        }
        Conductor c = fichaDe(usuarioId);
        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (java.io.IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer el archivo.");
        }
        String nombre = archivo.getOriginalFilename() == null ? "documento" : archivo.getOriginalFilename();
        if (nombre.length() > 150) {
            nombre = nombre.substring(nombre.length() - 150);
        }
        Documento d;
        if (Documento.LICENCIA.equals(tipo)) {
            d = Documento.licencia(c.getId(), archivos.guardar(datos, EXTENSIONES.get(mime), carpetaDe(c), "licencia"), nombre, mime);
        } else if (Documento.PERMISO.equals(tipo)) {
            Vehiculo v = vehiculos.findByConductorIdOrderById(c.getId()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Registra tu vehículo antes de subir el permiso de circulación."));
            d = Documento.permiso(v.getId(), archivos.guardar(datos, EXTENSIONES.get(mime), carpetaDe(c), "permiso-" + v.getPatente()), nombre, mime);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de documento no válido.");
        }
        return respuesta(documentos.save(d));
    }

    /** Carpeta del conductor en S3: su nombre y su id (dos conductores pueden llamarse igual) */
    private static String carpetaDe(Conductor c) {
        return c.getNombre() + " " + c.getId();
    }

    // ------------------------------------------------------------------ fotos (CP-CON-02)

    private static final Map<String, String> FOTOS = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    private static final int MAX_FOTO = 3 * 1024 * 1024;

    /** El conductor sube su foto o la de su vehículo; reemplaza la anterior. Devuelve su ficha actualizada */
    @Transactional
    public ConductorResponse subirFoto(long usuarioId, boolean delVehiculo, MultipartFile archivo) {
        String mime = archivo.getContentType();
        if (archivo.isEmpty() || mime == null || !FOTOS.containsKey(mime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Adjunta una foto JPG, PNG o WEBP.");
        }
        if (archivo.getSize() > MAX_FOTO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La foto no puede superar los 3 MB.");
        }
        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (java.io.IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la foto.");
        }
        Conductor c = fichaDe(usuarioId);
        String anterior;
        if (delVehiculo) {
            Vehiculo v = vehiculos.findByConductorIdOrderById(c.getId()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Registra tu vehículo antes de subir su foto."));
            anterior = v.getFotoRef();
            v.setFotoRef(archivos.guardar(datos, FOTOS.get(mime), carpetaDe(c), "foto-vehiculo-" + v.getPatente()));
        } else {
            anterior = c.getFotoRef();
            c.setFotoRef(archivos.guardar(datos, FOTOS.get(mime), carpetaDe(c), "foto-conductor"));
        }
        if (anterior != null) {
            archivos.eliminar(anterior);
        }
        return respuesta(c);
    }

    /** Foto del conductor o del vehículo (datos públicos del servicio, como el nombre y la patente) */
    @Transactional(readOnly = true)
    public Archivo foto(boolean delVehiculo, long id) {
        String ref = delVehiculo
            ? vehiculos.findById(id).map(Vehiculo::getFotoRef).orElse(null)
            : conductores.findById(id).map(Conductor::getFotoRef).orElse(null);
        if (ref == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sin foto.");
        }
        byte[] datos = archivos.leer(ref);
        return new Archivo(datos, tipoImagen(datos), delVehiculo ? "vehiculo" : "conductor");
    }

    /** Tipo de la imagen según sus primeros bytes */
    private static String tipoImagen(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 11 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E') return "image/webp";
        return "image/jpeg";
    }

    /** Ruta de la foto con una versión: cambia al reemplazarla, así el navegador no muestra la anterior */
    private static String fotoUrl(String recurso, Long id, String ref) {
        return ref == null ? null : "/api/" + recurso + "/" + id + "/foto?v=" + Integer.toHexString(ref.hashCode());
    }

    @Transactional(readOnly = true)
    public List<DocumentoResponse> pendientes() {
        return documentos.findByEstadoOrderBySubidoEn(Documento.PENDIENTE).stream().map(this::respuesta).toList();
    }

    public record Archivo(byte[] datos, String mimeType, String nombre) {
    }

    /** Archivo del documento: lo ve el administrador o el conductor dueño */
    @Transactional(readOnly = true)
    public Archivo archivo(long documentoId, long usuarioId, boolean esAdmin) {
        Documento d = documentos.findById(documentoId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Documento no encontrado."));
        if (!esAdmin && !esDueno(d, usuarioId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes acceso a este documento.");
        }
        return new Archivo(archivos.leer(d.getArchivoRef()), d.getMimeType(), d.getNombreArchivo());
    }

    @Transactional
    public DocumentoResponse revisar(long documentoId, boolean aprobado, String nota, long adminId) {
        Documento d = documentos.findById(documentoId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Documento no encontrado."));
        if (!aprobado && (nota == null || nota.trim().length() < 5)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explica el motivo del rechazo (mínimo 5 caracteres).");
        }
        d.revisar(aprobado, nota == null ? null : nota.trim(), adminId);
        return respuesta(d);
    }

    // ------------------------------------------------------------------ habilitación

    /**
     * Regla de negocio de la que flota-service es dueño: un conductor está habilitado si está activo
     * y su última licencia está aprobada; un vehículo, si está activo y su último permiso está aprobado.
     */
    @Transactional(readOnly = true)
    public Habilitacion habilitacion(long conductorId, Long vehiculoId) {
        Conductor c = conductores.findById(conductorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conductor no encontrado."));
        boolean conductorOk = c.isActivo() && licencia(c.getId()).map(d -> Documento.APROBADO.equals(d.getEstado())).orElse(false);
        Boolean vehiculoOk = null;
        boolean vehiculoInactivo = false;
        if (vehiculoId != null) {
            Vehiculo v = vehiculos.findById(vehiculoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado."));
            vehiculoInactivo = !v.isActivo();
            vehiculoOk = v.isActivo() && permiso(v.getId()).map(d -> Documento.APROBADO.equals(d.getEstado())).orElse(false);
        }
        boolean habilitado = conductorOk && (vehiculoOk == null || vehiculoOk);
        String motivo = habilitado ? null
            : !c.isActivo() ? "El conductor está desactivado."
            : !conductorOk ? "La licencia de conducir del conductor no está aprobada."
            : vehiculoInactivo ? "El vehículo está desactivado."
            : "El permiso de circulación del vehículo no está aprobado.";
        return new Habilitacion(conductorId, conductorOk, vehiculoId, vehiculoOk, habilitado, motivo);
    }

    /** Datos públicos (sin documentos ni teléfono) del conductor y, si se indica, de su vehículo */
    @Transactional(readOnly = true)
    public FlotaDtos.ResumenConductor resumen(long conductorId, Long vehiculoId) {
        Conductor c = conductores.findById(conductorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conductor no encontrado."));
        FlotaDtos.ResumenVehiculo v = vehiculoId == null ? null : vehiculos.findById(vehiculoId)
            .map(x -> new FlotaDtos.ResumenVehiculo(x.getId(), x.getMarcaModelo(), x.getPatente(), x.getAnio(), x.getDescripcion(),
                fotoUrl("vehiculos", x.getId(), x.getFotoRef())))
            .orElse(null);
        return new FlotaDtos.ResumenConductor(c.getId(), c.getNombre(), c.getDescripcion(), v, fotoUrl("conductores", c.getId(), c.getFotoRef()));
    }

    /** Id de conductor de un usuario (para validar que consulta su propia habilitación) */
    @Transactional(readOnly = true)
    public Long conductorIdDe(long usuarioId) {
        return conductores.findByUsuarioId(usuarioId).map(Conductor::getId).orElse(null);
    }

    // ------------------------------------------------------------------ auxiliares

    private Conductor fichaDe(long usuarioId) {
        return conductores.findByUsuarioId(usuarioId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Primero completa tus datos de conductor."));
    }

    private java.util.Optional<Documento> licencia(long conductorId) {
        return documentos.findFirstByTipoAndConductorIdOrderBySubidoEnDescIdDesc(Documento.LICENCIA, conductorId);
    }

    private java.util.Optional<Documento> permiso(long vehiculoId) {
        return documentos.findFirstByTipoAndVehiculoIdOrderBySubidoEnDescIdDesc(Documento.PERMISO, vehiculoId);
    }

    private boolean esDueno(Documento d, long usuarioId) {
        Long conductorId = conductorIdDe(usuarioId);
        if (conductorId == null) {
            return false;
        }
        if (d.getConductorId() != null) {
            return d.getConductorId().equals(conductorId);
        }
        return vehiculos.findById(d.getVehiculoId()).map(v -> conductorId.equals(v.getConductorId())).orElse(false);
    }

    private static String limpiar(String s) {
        return s == null || s.isBlank() ? null : s.trim().replaceAll("\\s+", " ");
    }

    private ConductorResponse respuesta(Conductor c) {
        EstadoDocumento lic = licencia(c.getId()).map(EstadoDocumento::de).orElse(EstadoDocumento.SIN_DOCUMENTO);
        List<VehiculoResponse> vs = vehiculos.findByConductorIdOrderById(c.getId()).stream().map(this::respuesta).toList();
        return new ConductorResponse(c.getId(), c.getUsuarioId(), c.getNombre(), c.getTelefono(), c.getClaseLicencia(),
            c.getDescripcion(), c.isActivo(), lic, vs, fotoUrl("conductores", c.getId(), c.getFotoRef()));
    }

    private VehiculoResponse respuesta(Vehiculo v) {
        EstadoDocumento per = permiso(v.getId()).map(EstadoDocumento::de).orElse(EstadoDocumento.SIN_DOCUMENTO);
        return new VehiculoResponse(v.getId(), v.getConductorId(), v.getMarcaModelo(), v.getPatente(), v.getAnio(),
            v.getCapacidad(), v.getDescripcion(), v.isActivo(), per, fotoUrl("vehiculos", v.getId(), v.getFotoRef()));
    }

    private DocumentoResponse respuesta(Documento d) {
        String titular = d.getConductorId() != null
            ? conductores.findById(d.getConductorId()).map(Conductor::getNombre).orElse("")
            : vehiculos.findById(d.getVehiculoId()).map(v -> v.getMarcaModelo() + " · " + v.getPatente()).orElse("");
        return new DocumentoResponse(d.getId(), d.getTipo(), d.getConductorId(), d.getVehiculoId(), d.getNombreArchivo(),
            d.getMimeType(), d.getSubidoEn(), d.getEstado(), d.getNotaRevision(), titular);
    }
}
