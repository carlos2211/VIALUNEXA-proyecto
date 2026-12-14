import { DocButton, ReviewBadge } from '../../components/DocStatus'
import { FleetPhoto, Plate } from '../../components/FleetPhoto'
import { isClosed } from '../../lib/constants'
import type { Booking, Fleet, FleetEntry } from '../../types'

/** Ficha compacta de un conductor o vehículo, con su estado y acciones */
function FleetCell({ entry: x }: { entry: FleetEntry }) {
  return (
    <div className="fleetcell">
      <FleetPhoto entry={x} className="fleetthumb" />
      <div className="fleetinfo">
        <strong>
          {x.name}
          {x.kind === 'vehicle' && x.year ? ' ' + x.year : ''}
        </strong>{' '}
        <ReviewBadge entry={x} />
        {x.review?.status === 'Rechazado' && <div className="hint danger-text">Motivo: {x.review.note}</div>}
        <div className="hint">
          <Plate entry={x} />
          {[x.license && 'Licencia ' + x.license, x.phone, x.capacity && `${x.capacity} pasajeros`, x.detail]
            .filter(Boolean)
            .join(' · ')}
        </div>
        {x.document && (
          <div className="fleetactions">
            <DocButton doc={x.document} />
          </div>
        )}
      </div>
    </div>
  )
}

/** Eliminar conductor: deshabilitado si tiene viajes que aún no terminan (el servidor lo vuelve a validar) */
function DeleteDriver({ driver, active, busy, onDelete }: { driver: FleetEntry; active: Booking[]; busy: boolean; onDelete: () => void }) {
  return (
    <div className="fleetactions">
      <button
        type="button"
        className="danger"
        disabled={busy || active.length > 0}
        onClick={onDelete}
        aria-label={`Eliminar al conductor ${driver.name}`}
      >
        🗑️ Eliminar conductor
      </button>
      {active.length > 0 && (
        <div className="hint">
          No se puede eliminar: tiene {active.length === 1 ? 'un viaje pendiente o en curso' : active.length + ' viajes pendientes o en curso'} (
          {active.map(b => b.id).join(', ')}). {active.length === 1 ? 'Cancélalo o asígnalo' : 'Cancélalos o asígnalos'} a otro conductor.
        </div>
      )}
    </div>
  )
}

interface Props {
  fleet: Fleet
  bookings: Booking[]
  busy: boolean
  onDeleteDriver: (d: FleetEntry, vehicles: FleetEntry[]) => void
}

/** Listado de la flota: cada conductor junto al vehículo que registró */
export function FleetList({ fleet, bookings, busy, onDeleteDriver }: Props) {
  const vehiclesOf = (d: FleetEntry) => (d.userId ? fleet.vehicles.filter(v => v.userId === d.userId) : [])
  const linked = new Set(fleet.drivers.flatMap(d => vehiclesOf(d).map(v => v.id)))
  // Vehículos sin conductor asociado (de la empresa o creados manualmente)
  const loose = fleet.vehicles.filter(v => !linked.has(v.id))

  if (!fleet.drivers.length && !fleet.vehicles.length) return <p className="hint">Todavía no hay registros.</p>

  return (
    <div className="fleetlist" role="table" aria-label="Conductores y sus vehículos">
      <div className="fleetrow fleethead" role="row">
        <span role="columnheader">Conductor</span>
        <span role="columnheader">Vehículo registrado</span>
      </div>
      {fleet.drivers.map(d => {
        const own = vehiclesOf(d)
        return (
          <div key={d.id} className="fleetrow" role="row">
            <div role="cell">
              <FleetCell entry={d} />
              <DeleteDriver
                driver={d}
                active={bookings.filter(b => b.driverId === d.id && !isClosed(b.status))}
                busy={busy}
                onDelete={() => onDeleteDriver(d, own)}
              />
            </div>
            <div role="cell" className="fleetvehicles">
              {own.length ? (
                own.map(v => <FleetCell key={v.id} entry={v} />)
              ) : (
                <div className="fleetempty">Sin vehículo registrado</div>
              )}
            </div>
          </div>
        )
      })}
      {loose.map(v => (
        <div key={v.id} className="fleetrow" role="row">
          <div role="cell">
            <div className="fleetempty">🏢 Vehículo de la empresa (sin conductor asociado)</div>
          </div>
          <div role="cell" className="fleetvehicles">
            <FleetCell entry={v} />
          </div>
        </div>
      ))}
    </div>
  )
}
