package cl.vialunexa.reservas.reserva;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Avisos por correo (adaptador). Esta versión registra el aviso como "Simulado"; para producción
 * se agrega el envío por SMTP con la misma interfaz, sin tocar las reglas de negocio.
 */
@Component
class Notificador {

    private static final Logger log = LoggerFactory.getLogger(Notificador.class);

    private final NotificacionRepository notificaciones;

    Notificador(NotificacionRepository notificaciones) {
        this.notificaciones = notificaciones;
    }

    void avisar(Reserva r, String tipo) {
        if (r.getContactoEmail() == null || r.getContactoEmail().isBlank()) {
            return;
        }
        notificaciones.save(new Notificacion(r.getId(), r.getContactoEmail(), tipo, "Simulado"));
        log.info("Aviso '{}' de la reserva {} para {} (envío simulado)", tipo, r.getCodigo(), r.getContactoEmail());
    }
}
