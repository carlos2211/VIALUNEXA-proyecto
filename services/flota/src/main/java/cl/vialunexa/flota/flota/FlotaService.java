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

    /**
     * El administrador elimina a un conductor junto con sus vehículos, documentos y archivos.
     * No se permite si tiene viajes pendientes o en curso: primero hay que cancelarlos o asignarlos
     * a otro conductor. Los viajes ya finalizados o cancelados se conservan como historial.
     * La consulta a reservas-service se hace fuera de la transacción para no retener una conexión
     * a la base de datos mientras se espera la respuesta.
     */
    public void eliminarConductor(long conductorId, String token) {
        if (!conductores.existsById(conductorId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El conductor no existe.");
        }
        List<String> activos = reservas.viajesActivos(conductorId, token);
        if (!activos.isEmpty()) {
            boolean uno = activos.size() == 1;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El conductor tiene "
                + (uno ? "1 viaje pendiente o en curso (" : activos.size() + " viajes pendientes o en curso (")
                + String.join(", ", activos) + "). " + (uno ? "Cancélalo o asígnalo" : "Cancélalos o asígnalos")
                + " a otro conductor antes de eliminarlo.");
        }
        transaccion.executeWithoutResult(s -> {
            List<Long> idsVehiculos = vehiculos.findByConductorIdOrderById(conductorId).stream().map(Vehiculo::getId).toList();
            var docs = new ArrayList<>(documentos.findByConductorId(conductorId));
            if (!idsVehiculos.isEmpty()) {
                docs.addAll(documentos.findByVehiculoIdIn(idsVehiculos));
            }
            docs.forEach(d -> archivos.eliminar(d.getArchivoRef()));
            documentos.deleteAll(docs);
            vehiculos.deleteAllById(idsVehiculos);
            conductores.deleteById(conductorId);
        });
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
            d = Documento.licencia(c.getId(), archivos.guardar(datos, EXTENSIONES.get(mime)), nombre, mime);
        } else if (Documento.PERMISO.equals(tipo)) {
            Vehiculo v = vehiculos.findByConductorIdOrderById(c.getId()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Registra tu vehículo antes de subir el permiso de circulación."));
            d = Documento.permiso(v.getId(), archivos.guardar(datos, EXTENSIONES.get(mime)), nombre, mime);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de documento no válido.");
        }
        return respuesta(documentos.save(d));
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
        if (vehiculoId != null) {
            Vehiculo v = vehiculos.findById(vehiculoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado."));
            vehiculoOk = v.isActivo() && permiso(v.getId()).map(d -> Documento.APROBADO.equals(d.getEstado())).orElse(false);
        }
        boolean habilitado = conductorOk && (vehiculoOk == null || vehiculoOk);
        String motivo = habilitado ? null
            : !conductorOk ? "La licencia de conducir del conductor no está aprobada."
            : "El permiso de circulación del vehículo no está aprobado.";
        return new Habilitacion(conductorId, conductorOk, vehiculoId, vehiculoOk, habilitado, motivo);
    }

    /** Datos públicos (sin documentos ni teléfono) del conductor y, si se indica, de su vehículo */
    @Transactional(readOnly = true)
    public FlotaDtos.ResumenConductor resumen(long conductorId, Long vehiculoId) {
        Conductor c = conductores.findById(conductorId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conductor no encontrado."));
        FlotaDtos.ResumenVehiculo v = vehiculoId == null ? null : vehiculos.findById(vehiculoId)
            .map(x -> new FlotaDtos.ResumenVehiculo(x.getId(), x.getMarcaModelo(), x.getPatente(), x.getAnio(), x.getDescripcion()))
            .orElse(null);
        return new FlotaDtos.ResumenConductor(c.getId(), c.getNombre(), c.getDescripcion(), v);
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
            c.getDescripcion(), c.isActivo(), lic, vs);
    }

    private VehiculoResponse respuesta(Vehiculo v) {
        EstadoDocumento per = permiso(v.getId()).map(EstadoDocumento::de).orElse(EstadoDocumento.SIN_DOCUMENTO);
        return new VehiculoResponse(v.getId(), v.getConductorId(), v.getMarcaModelo(), v.getPatente(), v.getAnio(),
            v.getCapacidad(), v.getDescripcion(), v.isActivo(), per);
    }

    private DocumentoResponse respuesta(Documento d) {
        String titular = d.getConductorId() != null
            ? conductores.findById(d.getConductorId()).map(Conductor::getNombre).orElse("")
            : vehiculos.findById(d.getVehiculoId()).map(v -> v.getMarcaModelo() + " · " + v.getPatente()).orElse("");
        return new DocumentoResponse(d.getId(), d.getTipo(), d.getConductorId(), d.getVehiculoId(), d.getNombreArchivo(),
            d.getMimeType(), d.getSubidoEn(), d.getEstado(), d.getNotaRevision(), titular);
    }
}
