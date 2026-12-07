package cl.vialunexa.catalogo.catalogo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Tarifas (F07) y tipos de servicio */
@RestController
public class CatalogoController {

    public record TarifaResponse(Long id, String modalidad, String nombre, int tarifaBase, int valorKm,
        int valorHoraEspera, LocalDateTime vigenteDesde) {
        static TarifaResponse de(Tarifa t) {
            String nombre = "vehiculo".equals(t.getModalidad()) ? "Viaje con conductor" : "Chofer para mi auto";
            return new TarifaResponse(t.getId(), t.getModalidad(), nombre, t.getTarifaBase(), t.getValorKm(),
                t.getValorHoraEspera(), t.getVigenteDesde());
        }
    }

    public record TipoServicioResponse(Long id, String nombre, String icono) {
    }

    public record NuevaTarifa(
        @NotNull @Pattern(regexp = "vehiculo|conductor", message = "La modalidad debe ser vehiculo o conductor.") String modalidad,
        @NotNull @Min(value = 0, message = "No puede ser negativa.") @Max(value = 1_000_000, message = "Máximo $1.000.000.") Integer tarifaBase,
        @NotNull @Min(value = 0, message = "No puede ser negativo.") @Max(value = 1_000_000, message = "Máximo $1.000.000.") Integer valorKm,
        @NotNull @Min(value = 0, message = "No puede ser negativo.") @Max(value = 1_000_000, message = "Máximo $1.000.000.") Integer valorHoraEspera) {
    }

    private final TarifaRepository tarifas;
    private final TipoServicioRepository servicios;

    public CatalogoController(TarifaRepository tarifas, TipoServicioRepository servicios) {
        this.tarifas = tarifas;
        this.servicios = servicios;
    }

    /** Tarifa vigente de cada modalidad (público) */
    @GetMapping("/api/tarifas")
    @Transactional(readOnly = true)
    public List<TarifaResponse> vigentes() {
        return Stream.of("vehiculo", "conductor")
            .map(m -> tarifas.findFirstByModalidadOrderByVigenteDesdeDescIdDesc(m).map(TarifaResponse::de).orElse(null))
            .filter(t -> t != null)
            .toList();
    }

    /** Tarifa vigente de una modalidad: la usa reservas-service para cotizar */
    @GetMapping("/api/tarifas/vigente")
    @Transactional(readOnly = true)
    public TarifaResponse vigente(@RequestParam String modalidad) {
        return tarifas.findFirstByModalidadOrderByVigenteDesdeDescIdDesc(modalidad).map(TarifaResponse::de)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No hay tarifa para la modalidad " + modalidad));
    }

    /** Historial de una modalidad (administrador) */
    @GetMapping("/api/tarifas/historial")
    @Transactional(readOnly = true)
    public List<TarifaResponse> historial(@RequestParam String modalidad) {
        return tarifas.findByModalidadOrderByVigenteDesdeDescIdDesc(modalidad).stream().map(TarifaResponse::de).toList();
    }

    /** Nueva tarifa vigente (administrador): no modifica las anteriores */
    @PostMapping("/api/tarifas")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public TarifaResponse crear(@Valid @RequestBody NuevaTarifa t, @AuthenticationPrincipal Jwt jwt) {
        Tarifa nueva = tarifas.save(new Tarifa(t.modalidad(), t.tarifaBase(), t.valorKm(), t.valorHoraEspera(),
            Long.parseLong(jwt.getSubject())));
        return TarifaResponse.de(nueva);
    }

    @GetMapping("/api/servicios")
    @Transactional(readOnly = true)
    public List<TipoServicioResponse> servicios() {
        return servicios.findByActivoTrueOrderById().stream()
            .map(s -> new TipoServicioResponse(s.getId(), s.getNombre(), s.getIcono())).toList();
    }
}
