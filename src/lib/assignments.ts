import { isClosed } from './constants'
import type { Booking } from '../types'

/**
 * Misma regla que aplica reservas-service al asignar: un conductor (o vehículo) no puede tener
 * dos viajes activos cuyos horarios se crucen, contando la espera solicitada.
 * Aquí solo sirve para avisar al administrador antes de guardar; la validación real la hace el servidor
 * (con bloqueo por conductor, para que dos asignaciones simultáneas no se crucen).
 */
export const overlaps = (a: Booking, b: Booking) => a.start < b.end && b.start < a.end

/** Otros viajes activos que ya ocupan el horario de `booking`, por id de conductor y de vehículo */
export function busyFor(booking: Booking, bookings: Booking[]) {
  const drivers = new Map<string, Booking>()
  const vehicles = new Map<string, Booking>()
  for (const other of bookings) {
    if (other.apiId === booking.apiId || isClosed(other.status) || !overlaps(booking, other)) continue
    if (other.driverId && !drivers.has(other.driverId)) drivers.set(other.driverId, other)
    if (other.vehicleId && !vehicles.has(other.vehicleId)) vehicles.set(other.vehicleId, other)
  }
  return { drivers, vehicles }
}
