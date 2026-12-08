package cl.vialunexa.reservas.reserva;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serializa las asignaciones de un mismo conductor o vehículo: dentro de la transacción de la
 * asignación se hace UPDATE sobre su fila de bloqueo, lo que obliga a una segunda asignación
 * simultánea a esperar a que la primera termine. Así no se crean dos viajes que se traslapen.
 */
@Component
class Bloqueos {

    private final JdbcTemplate jdbc;
    private final Bloqueos.Filas filas;

    Bloqueos(JdbcTemplate jdbc, Bloqueos.Filas filas) {
        this.jdbc = jdbc;
        this.filas = filas;
    }

    /** Debe llamarse dentro de una transacción: el bloqueo dura hasta que esta termina */
    void bloquear(String tipo, long recursoId) {
        filas.asegurar(tipo, recursoId);
        jdbc.update("UPDATE bloqueo_recurso SET usos = usos + 1 WHERE tipo = ? AND recurso_id = ?", tipo, recursoId);
    }

    @Component
    static class Filas {
        private final JdbcTemplate jdbc;

        Filas(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        /** Crea la fila de bloqueo en una transacción aparte (si otra la creó a la vez, no pasa nada) */
        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public void asegurar(String tipo, long recursoId) {
            Integer existe = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bloqueo_recurso WHERE tipo = ? AND recurso_id = ?", Integer.class, tipo, recursoId);
            if (existe != null && existe == 0) {
                try {
                    jdbc.update("INSERT INTO bloqueo_recurso (tipo, recurso_id, usos) VALUES (?, ?, 0)", tipo, recursoId);
                } catch (DataIntegrityViolationException yaExiste) {
                    // otra transacción la creó al mismo tiempo
                }
            }
        }
    }
}
