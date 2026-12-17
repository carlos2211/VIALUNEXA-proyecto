package cl.vialunexa.flota.archivos;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Objetos en un bucket de Amazon S3. Se activa solo si hay bucket y credenciales (variables S3_BUCKET,
 * AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY y, con AWS Academy, AWS_SESSION_TOKEN).
 */
public interface ObjetosS3 {

    boolean activo();

    void subir(String clave, byte[] datos);

    byte[] bajar(String clave);

    void borrar(String clave);

    @Component
    class Aws implements ObjetosS3 {

        private static final Logger log = LoggerFactory.getLogger(Aws.class);

        private final String bucket;
        private final S3Client s3;

        public Aws(@Value("${app.s3.bucket:}") String bucket, @Value("${app.s3.region}") String region,
                   @Value("${app.s3.access-key:}") String accessKey, @Value("${app.s3.secret-key:}") String secretKey,
                   @Value("${app.s3.session-token:}") String sessionToken, @Value("${app.s3.timeout-ms}") int timeoutMs) {
            this.bucket = bucket == null ? "" : bucket.trim();
            if (this.bucket.isEmpty() || accessKey.isBlank() || secretKey.isBlank()) {
                this.s3 = null;
                log.info("Amazon S3 no configurado: los archivos se guardan solo en la base de datos");
                return;
            }
            // AWS Academy entrega credenciales temporales: incluyen un token de sesión
            AwsCredentials credenciales = sessionToken.isBlank()
                ? AwsBasicCredentials.create(accessKey.trim(), secretKey.trim())
                : AwsSessionCredentials.create(accessKey.trim(), secretKey.trim(), sessionToken.trim());
            this.s3 = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(credenciales))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                    .connectionTimeout(Duration.ofMillis(Math.min(timeoutMs, 3000)))
                    .socketTimeout(Duration.ofMillis(timeoutMs)))
                .build();
            log.info("Amazon S3 activo: bucket {} en {} (con copia en la base de datos)", this.bucket, region);
        }

        @Override
        public boolean activo() {
            return s3 != null;
        }

        @Override
        public void subir(String clave, byte[] datos) {
            s3.putObject(b -> b.bucket(bucket).key(clave), RequestBody.fromBytes(datos));
        }

        @Override
        public byte[] bajar(String clave) {
            return s3.getObjectAsBytes(b -> b.bucket(bucket).key(clave)).asByteArray();
        }

        @Override
        public void borrar(String clave) {
            s3.deleteObject(b -> b.bucket(bucket).key(clave));
        }
    }
}
