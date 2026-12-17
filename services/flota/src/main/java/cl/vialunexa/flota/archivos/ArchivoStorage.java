package cl.vialunexa.flota.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Adaptador de almacenamiento de archivos (patrón Adaptador de la arquitectura): fotos y documentos.
 * Se usa {@link Nube}: guarda en Amazon S3 y deja una copia en la base de datos ({@link BaseDatos}),
 * de modo que los archivos siguen disponibles aunque S3 no responda (con AWS Academy las credenciales vencen).
 */
public interface ArchivoStorage {

    /** Guarda el archivo y devuelve su referencia (por ejemplo "s3:flota/abc.jpg|db:15" o "db:15") */
    String guardar(byte[] datos, String extension);

    /**
     * Igual que {@link #guardar(byte[], String)}, pero indica la carpeta (por ejemplo, la del conductor)
     * y el nombre del archivo, para que en S3 quede ordenado. Los almacenamientos sin carpetas lo ignoran.
     */
    default String guardar(byte[] datos, String extension, String carpeta, String nombre) {
        return guardar(datos, extension);
    }

    byte[] leer(String referencia);

    /** Borra el archivo; si ya no existe, no hace nada */
    void eliminar(String referencia);

    /**
     * S3 como almacenamiento principal y la base de datos como respaldo. Al guardar: copia en la base y
     * sube a S3; si S3 falla, queda solo la copia. Al leer: S3 primero y, si no responde, la copia.
     */
    @Component
    @Primary
    class Nube implements ArchivoStorage {

        private static final Logger log = LoggerFactory.getLogger(Nube.class);
        private static final String PREFIJO = "s3:";

        private final BaseDatos base;
        private final ObjetosS3 s3;

        public Nube(BaseDatos base, ObjetosS3 s3) {
            this.base = base;
            this.s3 = s3;
        }

        @Override
        public String guardar(byte[] datos, String extension) {
            return guardar(datos, extension, null, null);
        }

        /** Clave en S3: flota/{carpeta}/{nombre}-{id corto}.{ext}, p. ej. flota/pedro-soto-diaz-12/foto-conductor-3f9a1c2b7d4e.jpg */
        @Override
        public String guardar(byte[] datos, String extension, String carpeta, String nombre) {
            String copia = base.guardar(datos, extension);
            if (!s3.activo()) {
                return copia;
            }
            String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            String dir = segmento(carpeta);
            String archivo = segmento(nombre);
            String clave = "flota/" + (dir.isEmpty() ? "" : dir + "/") + (archivo.isEmpty() ? "" : archivo + "-") + id + "." + extension;
            try {
                s3.subir(clave, datos);
                return PREFIJO + clave + "|" + copia;
            } catch (RuntimeException e) {
                log.warn("No se pudo subir {} a S3 ({}); queda solo la copia en la base de datos", clave, e.getMessage());
                return copia;
            }
        }

        @Override
        public byte[] leer(String referencia) {
            if (!referencia.startsWith(PREFIJO)) {
                return base.leer(referencia);
            }
            String[] partes = partes(referencia);
            if (s3.activo()) {
                try {
                    return s3.bajar(partes[0]);
                } catch (RuntimeException e) {
                    log.warn("No se pudo leer {} desde S3 ({}); se usa la copia de la base de datos", partes[0], e.getMessage());
                }
            }
            return base.leer(partes[1]);
        }

        @Override
        public void eliminar(String referencia) {
            if (!referencia.startsWith(PREFIJO)) {
                base.eliminar(referencia);
                return;
            }
            String[] partes = partes(referencia);
            if (s3.activo()) {
                try {
                    s3.borrar(partes[0]);
                } catch (RuntimeException e) {
                    log.warn("No se pudo borrar {} de S3: {}", partes[0], e.getMessage());
                }
            }
            base.eliminar(partes[1]);
        }

        /** "Pedro Soto Díaz 12" → "pedro-soto-diaz-12": solo letras sin tilde, números y guiones (no permite "../") */
        static String segmento(String texto) {
            if (texto == null) {
                return "";
            }
            String s = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
            return s.length() > 60 ? s.substring(0, 60).replaceAll("-+$", "") : s;
        }

        /** "s3:clave|db:15" → {clave, "db:15"} */
        private static String[] partes(String referencia) {
            int i = referencia.indexOf('|');
            if (i < 0) {
                throw new IllegalArgumentException("Referencia de archivo no válida");
            }
            return new String[] { referencia.substring(PREFIJO.length(), i), referencia.substring(i + 1) };
        }
    }

    /** Guarda el contenido en la tabla "archivo": sobrevive a reinicios y despliegues del servidor */
    @Component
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
