import { BookingCard } from '../components/BookingCard'
import { Paged } from '../components/Paged'
import { useAppData } from '../context/AppDataContext'
import { useAction } from '../hooks/useAction'
import type { Booking, BookingStatus, FleetEntry } from '../types'
import { DocReview } from './admin/DocReview'
import { FleetList } from './admin/FleetList'
import { RatesForm } from './admin/RatesForm'

/** Solicitudes recibidas: estado y asignación de conductor/vehículo */
export function AdminView({ hidden }: { hidden: boolean }) {
  const { bookings, fleet, loading, setBookingStatus, assign } = useAppData()
  const { busy, run } = useAction()

  const pending = bookings.filter(b => b.status === 'Pendiente').length
  const confirmed = bookings.filter(b => b.status === 'Confirmada').length
  const unassigned = bookings.filter(b => b.status === 'Pendiente' && !b.driverId).length

  function setStatus(b: Booking, status: BookingStatus) {
    run(() => setBookingStatus(b, status), 'Estado actualizado: ' + status)
  }

  // reservas-service valida que el conductor y el vehículo estén habilitados y libres en ese horario;
  // si no, responde 409 con el motivo, que se muestra tal cual
  function save(b: Booking, driverId: string, vehicleId: string) {
    if (!driverId && !b.driverId) return
    run(
      () => assign(b, driverId, vehicleId),
      driverId ? 'Asignación guardada: la reserva quedó confirmada.' : 'Asignación quitada: la reserva volvió a pendiente.',
    )
  }

  return (
    <section id="admin" className={hidden ? 'hidden' : undefined}>
      <div className="card">
        <h2>Panel de gestión de reservas</h2>
        <div className="kpi">
          <div>
            <span>Solicitudes</span>
            <strong>{bookings.length}</strong>
          </div>
          <div>
            <span>Pendientes</span>
            <strong>{pending}</strong>
          </div>
          <div>
            <span>Confirmadas</span>
            <strong>{confirmed}</strong>
          </div>
        </div>
        {unassigned > 0 && (
          <p className="hint">
            ⚠ {unassigned} solicitud{unassigned === 1 ? '' : 'es'} sin conductor. Al asignar uno, la reserva se confirma
            automáticamente.
          </p>
        )}
      </div>

      <div className="card">
        <h2>Solicitudes recibidas</h2>
        {bookings.length ? (
          <Paged
            items={bookings}
            label="solicitudes recibidas"
            render={b => (
              <BookingCard
                key={b.id}
                booking={b}
                fleet={fleet}
                collapsible
                admin={{
                  onStatus: s => setStatus(b, s),
                  onAssign: (d, v) => save(b, d, v),
                  bookings,
                  busy,
                }}
              />
            )}
          />
        ) : (
          <div className="empty">{loading ? 'Cargando solicitudes…' : 'Aún no hay reservas.'}</div>
        )}
      </div>
    </section>
  )
}

export function FleetView({ hidden }: { hidden: boolean }) {
  const { fleet, loading, bookings, deleteDriver, refresh } = useAppData()
  const { busy, run } = useAction()

  function remove(d: FleetEntry, vehicles: FleetEntry[]) {
    const extra = vehicles.length ? `, su vehículo (${vehicles.map(v => v.plate ?? v.name).join(', ')})` : ''
    if (!confirm(`¿Eliminar al conductor ${d.name}?\n\nSe borran su ficha${extra} y sus documentos. Esta acción no se puede deshacer.\nSus viajes ya finalizados se conservan en el historial y su cuenta de usuario sigue activa.`))
      return
    // si el servidor lo rechaza (por ejemplo, porque tiene un viaje nuevo), se recargan las solicitudes
    void run(() => deleteDriver(d.id), `Conductor ${d.name} eliminado.`).then(ok => {
      if (!ok) void refresh()
    })
  }

  return (
    <section id="fleet" className={hidden ? 'hidden' : undefined}>
      <DocReview />
      <div className="card">
        <h2>Conductores y vehículos</h2>
        <p className="hint">
          Cada conductor registra sus propios datos, vehículo y documentos desde su cuenta; aquí los revisas.
        </p>
        <p className="hint">
          <b>{fleet.drivers.length}</b> conductores · <b>{fleet.vehicles.length}</b> vehículos
        </p>
        {loading ? <p className="hint">Cargando la flota…</p> : <FleetList fleet={fleet} bookings={bookings} busy={busy} onDeleteDriver={remove} />}
      </div>
    </section>
  )
}

export function RatesView({ hidden }: { hidden: boolean }) {
  return (
    <section id="rates" className={hidden ? 'hidden' : undefined}>
      <RatesForm active={!hidden} />
    </section>
  )
}
