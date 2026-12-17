package cl.vialunexa.reservas.reserva;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Avisos por correo (adaptador). No se envían correos: cada aviso (solicitud recibida y reserva
 * confirmada) se registra en NOTIFICACION como "Simulado".
 *
 * Decisión del proyecto: el plan gratuito de Render bloquea la salida por los puertos SMTP (25, 465 y
 * 587) y enviar por un proveedor externo o pasar a un plan pagado no era prioritario para esta etapa.
 * Si más adelante se habilita, basta con enviar el correo aquí (por ejemplo, con la API HTTP de un
 * proveedor) y registrar "Enviado" o "Fallido", sin tocar las reglas de negocio.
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
