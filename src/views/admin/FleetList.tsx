import { DocButton, ReviewBadge } from '../../components/DocStatus'
import { FleetPhoto, Plate } from '../../components/FleetPhoto'
import { isClosed } from '../../lib/constants'
import type { ReactNode } from 'react'
import type { Booking, Fleet, FleetEntry } from '../../types'

/** Ficha compacta de un conductor o vehículo, con su estado y acciones */
function FleetCell({ entry: x, children }: { entry: FleetEntry; children?: ReactNode }) {
  const off = x.active === false
  return (
    <div className={off ? 'fleetcell fleet-off' : 'fleetcell'}>
      <FleetPhoto entry={x} className="fleetthumb" />
      <div className="fleetinfo">
        <strong>
          {x.name}
          {x.kind === 'vehicle' && x.year ? ' ' + x.year : ''}
        </strong>{' '}
        {off ? <span className="status fleet-off">⏸ Desactivado</span> : <ReviewBadge entry={x} />}
        {x.review?.status === 'Rechazado' && <div className="hint danger-text">Motivo: {x.review.note}</div>}
        <div className="hint">
          <Plate entry={x} />
          {[x.license && 'Licencia ' + x.license, x.phone, x.capacity && `${x.capacity} pasajeros`, x.detail]
            .filter(Boolean)
            .join(' · ')}
        </div>
        <div className="fleetactions">
          {x.document && <DocButton doc={x.document} />}
          {children}
        </div>
      </div>
    </div>
  )
}

const viajes = (n: number) => (n === 1 ? 'un viaje pendiente o en curso' : n + ' viajes pendientes o en curso')

/**
 * Acciones del administrador sobre un registro. Desactivar es la acción principal: conserva la ficha, los
 * documentos y el historial. Eliminar solo se ofrece a conductores sin ningún viaje (registros de prueba o
 * duplicados). El servidor vuelve a validar ambas reglas.
 */
function FleetActions({ entry, history, busy, onToggle, onDelete }: {
  entry: FleetEntry
  /** Viajes del registro (todos los estados) */
  history: Booking[]
  busy: boolean
  onToggle: () => void
  onDelete?: () => void
}) {
  const off = entry.active === false
  const active = history.filter(b => !isClosed(b.status))
  const quien = entry.kind === 'driver' ? 'al conductor ' + entry.name : 'el vehículo ' + (entry.plate ?? entry.name)
  return (
    <>
      <button
        type="button"
        className="secondary"
        disabled={busy || (!off && active.length > 0)}
        onClick={onToggle}
        aria-label={(off ? 'Activar ' : 'Desactivar ') + quien}
      >
        {off ? '▶️ Activar' : '⏸ Desactivar'}
      </button>
      {onDelete && history.length === 0 && (
        <button type="button" className="danger" disabled={busy} onClick={onDelete} aria-label={'Eliminar ' + quien}>
          🗑️ Eliminar
        </button>
      )}
      {!off && active.length > 0 && (
        <div className="hint">
          No se puede desactivar: tiene {viajes(active.length)} ({active.map(b => b.id).join(', ')}).{' '}
          {active.length === 1 ? 'Cancélalo o asígnalo' : 'Cancélalos o asígnalos'} a otro{' '}
          {entry.kind === 'driver' ? 'conductor' : 'vehículo'}.
        </div>
      )}
    </>
  )
}

interface Props {
  fleet: Fleet
  bookings: Booking[]
  busy: boolean
  onToggleActive: (x: FleetEntry) => void
  onDeleteDriver: (d: FleetEntry, vehicles: FleetEntry[]) => void
}

/** Listado de la flota: cada conductor junto al vehículo que registró */
export function FleetList({ fleet, bookings, busy, onToggleActive, onDeleteDriver }: Props) {
  const actions = (x: FleetEntry, onDelete?: () => void) => (
    <FleetActions
      entry={x}
      history={bookings.filter(b => (x.kind === 'driver' ? b.driverId : b.vehicleId) === x.id)}
      busy={busy}
      onToggle={() => onToggleActive(x)}
      onDelete={onDelete}
    />
  )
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
              <FleetCell entry={d}>{actions(d, () => onDeleteDriver(d, own))}</FleetCell>
            </div>
            <div role="cell" className="fleetvehicles">
              {own.length ? (
                own.map(v => (
                  <FleetCell key={v.id} entry={v}>
                    {actions(v)}
                  </FleetCell>
                ))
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
            <FleetCell entry={v}>{actions(v)}</FleetCell>
          </div>
        </div>
      ))}
    </div>
  )
}
