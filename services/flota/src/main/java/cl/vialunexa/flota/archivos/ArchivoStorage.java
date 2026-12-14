package cl.vialunexa.flota.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Adaptador de almacenamiento de archivos (patrón Adaptador de la arquitectura).
 * Hoy los archivos se guardan en la base de datos ({@link BaseDatos}); más adelante se puede
 * agregar una implementación con Amazon S3 que respete la misma interfaz, sin tocar el negocio.
 */
public interface ArchivoStorage {

    /** Guarda el archivo y devuelve su referencia (por ejemplo "db:15") */
    String guardar(byte[] datos, String extension);

    byte[] leer(String referencia);

    /** Borra el archivo; si ya no existe, no hace nada */
    void eliminar(String referencia);

    /** Guarda el contenido en la tabla "archivo": sobrevive a reinicios y despliegues del servidor */
    @Component
    @Primary
    class BaseDatos implements ArchivoStorage {

        private static final String PREFIJO = "db:";

        private final ArchivoRepository repo;
        private final Local local;

        public BaseDatos(ArchivoRepository repo, Local local) {
            this.repo = repo;
            this.local = local;
        }

        @Override
        @Transactional
        public String guardar(byte[] datos, String extension) {
            return PREFIJO + repo.save(new ArchivoGuardado(datos)).getId();
        }

        @Override
        @Transactional(readOnly = true)
        public byte[] leer(String referencia) {
            // documentos subidos antes de este cambio quedaron en la carpeta local
            if (referencia.startsWith(Local.PREFIJO)) {
                return local.leer(referencia);
            }
            if (!referencia.matches(PREFIJO + "\\d+")) {
                throw new IllegalArgumentException("Referencia de archivo no válida");
            }
            return repo.findById(Long.parseLong(referencia.substring(PREFIJO.length())))
                .map(ArchivoGuardado::getContenido)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El archivo ya no está disponible."));
        }

        @Override
        @Transactional
        public void eliminar(String referencia) {
            if (referencia.startsWith(Local.PREFIJO)) {
                local.eliminar(referencia);
            } else if (referencia.matches(PREFIJO + "\\d+")) {
                long id = Long.parseLong(referencia.substring(PREFIJO.length()));
                if (repo.existsById(id)) {
                    repo.deleteById(id);
                }
            }
        }
    }

    /** Carpeta local: solo para desarrollo y para leer documentos antiguos */
    @Component
    class Local implements ArchivoStorage {

        static final String PREFIJO = "local:";

        private final Path carpeta;

        public Local(@Value("${app.archivos.dir}") String carpeta) {
            this.carpeta = Path.of(carpeta);
        }

        @Override
        public String guardar(byte[] datos, String extension) {
            try {
                Files.createDirectories(carpeta);
                String nombre = UUID.randomUUID() + "." + extension;
                Files.write(carpeta.resolve(nombre), datos);
                return PREFIJO + nombre;
            } catch (IOException e) {
                throw new UncheckedIOException("No fue posible guardar el archivo", e);
            }
        }

        /** Ruta del archivo dentro de la carpeta; rechaza rutas que salgan de ella (p. ej. "../") */
        private Path ruta(String referencia) {
            Path ruta = carpeta.resolve(referencia.replaceFirst("^" + PREFIJO, "")).normalize();
            if (!ruta.startsWith(carpeta.normalize())) {
                throw new IllegalArgumentException("Referencia de archivo no válida");
            }
            return ruta;
        }

        @Override
        public void eliminar(String referencia) {
            try {
                Files.deleteIfExists(ruta(referencia));
            } catch (IOException e) {
                throw new UncheckedIOException("No fue posible borrar el archivo", e);
            }
        }

        @Override
        public byte[] leer(String referencia) {
            Path ruta = ruta(referencia);
            if (!Files.exists(ruta)) {
                // en Render el disco se borra al reiniciar: el archivo antiguo pudo perderse
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El archivo ya no está disponible. Pide al conductor que lo vuelva a subir.");
            }
            try {
                return Files.readAllBytes(ruta);
            } catch (IOException e) {
                throw new UncheckedIOException("No fue posible leer el archivo", e);
            }
        }
    }
}
