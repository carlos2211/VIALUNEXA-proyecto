package cl.vialunexa.usuarios.web;

import java.time.Instant;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Portada y versión publicada del servicio */
@RestController
public class InfoController {

    private final String commit;
    private final Instant inicio = Instant.now();

    public InfoController(@Value("${app.commit}") String commit) {
        this.commit = commit;
    }

    @GetMapping("/")
    public Map<String, Object> portada() {
        return Map.of("servicio", "usuarios-service", "estado", "en línea");
    }

    @GetMapping("/api/version")
    public Map<String, Object> version() {
        return Map.of("servicio", "usuarios-service", "commit", commit, "inicio", inicio.toString());
    }
}
