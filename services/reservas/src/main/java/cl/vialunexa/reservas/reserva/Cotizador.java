package cl.vialunexa.reservas.reserva;

import java.time.Duration;

import cl.vialunexa.reservas.clientes.Clientes.Tarifa;
import cl.vialunexa.reservas.reserva.ReservaDtos.CotizacionResponse;

/**
 * Cálculo del precio (F01), el mismo del prototipo pero en el servidor, que es la única
 * fuente confiable: total = tarifa base + km × valor por km + (minutos de espera / 60) × valor hora.
 * "Ida y regreso" cuenta los kilómetros dos veces.
 */
public final class Cotizador {

    /** Velocidad promedio para estimar la duración del viaje en ciudad */
    static final int KMH_PROMEDIO = 40;
    static final int DURACION_MINIMA_MIN = 60;

    private Cotizador() {
    }

    public static CotizacionResponse cotizar(Tarifa t, String trayecto, int kmIda, int minutosEspera) {
        int kmTotal = kmIda * ("vuelta".equals(trayecto) ? 2 : 1);
        int costoKm = kmTotal * t.valorKm();
        int costoEspera = (int) Math.round(minutosEspera / 60.0 * t.valorHoraEspera());
        return new CotizacionResponse(t.id(), t.modalidad(), t.tarifaBase(), kmTotal, costoKm, costoEspera,
            t.tarifaBase() + costoKm + costoEspera);
    }

    /** Duración estimada del servicio, incluida la espera: se usa para detectar traslapes al asignar */
    public static Duration duracion(int kmTotal, int minutosEspera) {
        long viaje = Math.max(DURACION_MINIMA_MIN, Math.round(kmTotal * 60.0 / KMH_PROMEDIO));
        return Duration.ofMinutes(viaje + minutosEspera);
    }
}
