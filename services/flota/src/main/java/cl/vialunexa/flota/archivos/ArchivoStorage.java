package cl.vialunexa.flota.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Adaptador de almacenamiento de archivos (patrón Adaptador de la arquitectura).
 * Esta implementación guarda en una carpeta local; para producción se agrega una
 * implementación con Amazon S3 que respete la misma interfaz, sin tocar el negocio.
 */
public interface ArchivoStorage {

    /** Guarda el archivo y devuelve su referencia (ruta o clave) */
    String guardar(byte[] datos, String extension);

    byte[] leer(String referencia);

    @Component
    class Local implements ArchivoStorage {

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
                return "local:" + nombre;
            } catch (IOException e) {
                throw new UncheckedIOException("No fue posible guardar el archivo", e);
            }
        }

        @Override
        public byte[] leer(String referencia) {
            String nombre = referencia.replaceFirst("^local:", "");
            // evita rutas fuera de la carpeta (p. ej. "../")
            Path ruta = carpeta.resolve(nombre).normalize();
            if (!ruta.startsWith(carpeta.normalize())) {
                throw new IllegalArgumentException("Referencia de archivo no válida");
            }
            try {
                return Files.readAllBytes(ruta);
            } catch (IOException e) {
                throw new UncheckedIOException("No fue posible leer el archivo", e);
            }
        }
    }
}
