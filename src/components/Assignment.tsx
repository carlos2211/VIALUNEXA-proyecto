import { useState } from 'react'
import { busyFor } from '../lib/assignments'
import { isApproved } from '../lib/documents'
import type { Booking, Fleet, FleetEntry } from '../types'
import { FleetPhoto, Plate } from './FleetPhoto'

const findById = (list: FleetEntry[], id: string) => list.find(x => x.id === id)

/** Vehiculo registrado por el propio conductor (si tiene cuenta) */
const vehicleOf = (fleet: Fleet, driver: FleetEntry | undefined) =>
  driver?.userId ? fleet.vehicles.find(v => v.userId === driver.userId) : undefined

export function AssignmentSummary({ booking, fleet }: { booking: Booking; fleet: Fleet }) {
  const driver = findById(fleet.drivers, booking.driverId)
  // Si no se asigno un vehículo explicito, se muestra el del conductor
  const vehicle = findById(fleet.vehicles, booking.vehicleId) ?? vehicleOf(fleet, driver)
  if (!driver && !vehicle) {
    // el conductor asignado se eliminó de la flota: el viaje queda en el historial
    return booking.driverId ? (
      <div className="assignment">
        <b>Servicio asignado</b>
        <p className="hint">El conductor de este viaje ya no está registrado en la flota.</p>
      </div>
    ) : null
  }

  return (
    <div className="assignment">
      <b>Servicio asignado</b>
      {driver && (
        <div className="profile">
          <FleetPhoto entry={driver} />
          <div>
            <b>Conductor: {driver.name}</b>
            <span className="hint">{driver.detail}</span>
          </div>
        </div>
      )}
      {booking.mode === 'conductor' ? (
        <div className="profile">
          <div className="photo-placeholder">🔑</div>
          <div>
            <b>Vehículo: el tuyo</b>
            <span className="hint">El conductor manejará tu propio automóvil.</span>
          </div>
        </div>
      ) : !vehicle ? (
        <div className="profile">
          <div className="photo-placeholder">🚘</div>
          <div>
            <b>Vehículo: por confirmar</b>
            <span className="hint">Te informaremos la marca, modelo y patente antes del viaje.</span>
          </div>
        </div>
      ) : (
        <div className="profile">
          <FleetPhoto entry={vehicle} />
          <div>
            <b>
              Vehículo: {vehicle.name}
              {vehicle.year ? ' · ' + vehicle.year : ''}
            </b>
            <span className="hint">
              Patente <Plate entry={vehicle} />
              {vehicle.detail}
            </span>
          </div>
        </div>
      )}
    </div>
  )
}

/** Reemplazos de conductor o vehículo del viaje (F09). Si quien mira no conoce al conductor anterior (el cliente), se omite el nombre */
export function ReassignmentHistory({ booking, fleet }: { booking: Booking; fleet: Fleet }) {
  if (!booking.reassignments.length) return null
  const nombre = (id: string) => findById(fleet.drivers, id)?.name
  const vehiculo = (id: string) => {
    const v = findById(fleet.vehicles, id)
    return v ? v.plate ?? v.name : undefined
  }
  return (
    <div className="assignment reassignments">
      <b>Cambios de conductor o vehículo</b>
      <ul>
        {booking.reassignments.map((r, i) => {
          const antes = nombre(r.fromDriver)
          const ahora = nombre(r.toDriver)
          const cambioVehiculo = r.fromVehicle !== r.toVehicle && vehiculo(r.fromVehicle) && vehiculo(r.toVehicle)
          return (
            <li key={i}>
              {r.status === 'En curso' ? '🚨 Reemplazo de emergencia durante el viaje' : '🔁 Cambio de asignación'} ·{' '}
              {r.date.slice(0, 10)} {r.date.slice(11, 16)}
              {r.fromDriver !== r.toDriver && (
                <div className="hint">{antes && ahora ? `Conductor: ${antes} → ${ahora}` : 'Se asignó otro conductor.'}</div>
              )}
              {cambioVehiculo && (
                <div className="hint">
                  Vehículo: {vehiculo(r.fromVehicle)} → {vehiculo(r.toVehicle)}
                </div>
              )}
              {r.reason && <div className="hint">Motivo: {r.reason}</div>}
            </li>
          )
        })}
      </ul>
    </div>
  )
}

interface EditorProps {
  booking: Booking
  fleet: Fleet
  /** Todas las reservas: para marcar a quienes ya tienen un viaje en ese horario */
  bookings: Booking[]
  busy?: boolean
  /** reason: motivo del reemplazo (obligatorio con el viaje en curso) */
  onSave: (driverId: string, vehicleId: string, reason?: string) => void
}

export function AssignmentEditor({ booking, fleet, bookings, busy, onSave }: EditorProps) {
  const [driverId, setDriverId] = useState(booking.driverId)
  const [vehicleId, setVehicleId] = useState(booking.vehicleId)
  const [reason, setReason] = useState('')
  // F09: con el viaje en curso solo se permite reemplazar (no quitar), con motivo
  const emergency = booking.status === 'En curso'
  const unchanged = driverId === booking.driverId && (booking.mode !== 'vehiculo' || vehicleId === booking.vehicleId)
  const withVehicle = booking.mode === 'vehiculo'
  const taken = busyFor(booking, bookings)

  // Solo se ofrecen registros con documentos aprobados (se mantiene visible el asignado actualmente)
  const options = (items: FleetEntry[], current: string, ocupados: Map<string, Booking>) => {
    const usable = items.filter(x => (isApproved(x) && x.active !== false) || x.id === current)
    const inactive = items.filter(x => x.active === false && x.id !== current).length
    const waiting = items.length - usable.length - inactive
    return (
      <>
        {!emergency && <option value="">Sin asignar</option>}
        {usable.map(x => {
          const otro = ocupados.get(x.id)
          return (
            <option key={x.id} value={x.id} disabled={!!otro && x.id !== current}>
              {x.name}
              {x.plate ? ' · ' + x.plate : ''}
              {x.active === false ? ' (desactivado)' : isApproved(x) ? '' : ' (documentos sin aprobar)'}
              {otro ? ` (ocupado: ${otro.id} de ${otro.time} a ${otro.end.slice(11, 16)})` : ''}
            </option>
          )
        })}
        {waiting > 0 && (
          <option disabled value="__waiting">
            {waiting} más esperando aprobación de documentos
          </option>
        )}
        {inactive > 0 && (
          <option disabled value="__inactive">
            {inactive} {inactive === 1 ? 'desactivado' : 'desactivados'} por el administrador
          </option>
        )}
      </>
    )
  }

  return (
    <div className={emergency ? 'assignment emergency' : 'assignment'}>
      <b>{emergency ? '🚨 Reemplazo de emergencia' : 'Asignación del servicio'}</b>
      {emergency && (
        <p className="hint">
          El viaje está en curso. Si el conductor o el vehículo no pueden continuar (falla, accidente, problema de salud),
          elige quién lo reemplaza e indica el motivo: queda registrado y el viaje sigue en curso con el nuevo conductor.
        </p>
      )}
      <p className="hint">
        Horario reservado: {booking.time} a {booking.end.slice(11, 16)} (incluye trayecto y espera). No se puede
        asignar a quien ya tenga otro viaje en ese horario.
      </p>
      <div className="grid" style={{ marginTop: 10 }}>
        <div className="field">
          <label htmlFor={`d-${booking.id}`}>Conductor</label>
          <select
            id={`d-${booking.id}`}
            value={driverId}
            onChange={e => {
              setDriverId(e.target.value)
              // Propone el vehículo del conductor elegido
              const own = vehicleOf(fleet, findById(fleet.drivers, e.target.value))
              if (own && isApproved(own) && !taken.vehicles.has(own.id)) setVehicleId(own.id)
            }}
          >
            {options(fleet.drivers, booking.driverId, taken.drivers)}
          </select>
        </div>
        {withVehicle && (
          <div className="field">
            <label htmlFor={`v-${booking.id}`}>Vehículo</label>
            <select id={`v-${booking.id}`} value={vehicleId} onChange={e => setVehicleId(e.target.value)}>
              {options(fleet.vehicles, booking.vehicleId, taken.vehicles)}
            </select>
          </div>
        )}
      </div>
      {emergency && (
        <div className="field">
          <label htmlFor={`m-${booking.id}`}>Motivo del reemplazo</label>
          <textarea
            id={`m-${booking.id}`}
            value={reason}
            maxLength={300}
            rows={2}
            placeholder="Ej.: falla mecánica del vehículo en ruta"
            onChange={e => setReason(e.target.value)}
          />
        </div>
      )}
      <button
        type="button"
        className={emergency ? 'danger' : 'secondary'}
        disabled={busy || (emergency && (unchanged || !reason.trim()))}
        onClick={() => onSave(driverId, withVehicle ? vehicleId : '', emergency ? reason : undefined)}
      >
        {busy ? 'Guardando…' : emergency ? 'Reemplazar conductor' : 'Guardar asignación'}
      </button>
      {emergency && unchanged && <p className="hint">Elige otro conductor o vehículo para el reemplazo.</p>}
    </div>
  )
}
