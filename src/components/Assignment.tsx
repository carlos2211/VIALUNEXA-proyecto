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

interface EditorProps {
  booking: Booking
  fleet: Fleet
  /** Todas las reservas: para marcar a quienes ya tienen un viaje en ese horario */
  bookings: Booking[]
  busy?: boolean
  onSave: (driverId: string, vehicleId: string) => void
}

export function AssignmentEditor({ booking, fleet, bookings, busy, onSave }: EditorProps) {
  const [driverId, setDriverId] = useState(booking.driverId)
  const [vehicleId, setVehicleId] = useState(booking.vehicleId)
  const withVehicle = booking.mode === 'vehiculo'
  const taken = busyFor(booking, bookings)

  // Solo se ofrecen registros con documentos aprobados (se mantiene visible el asignado actualmente)
  const options = (items: FleetEntry[], current: string, ocupados: Map<string, Booking>) => {
    const usable = items.filter(x => isApproved(x) || x.id === current)
    const waiting = items.length - usable.length
    return (
      <>
        <option value="">Sin asignar</option>
        {usable.map(x => {
          const otro = ocupados.get(x.id)
          return (
            <option key={x.id} value={x.id} disabled={!!otro && x.id !== current}>
              {x.name}
              {x.plate ? ' · ' + x.plate : ''}
              {isApproved(x) ? '' : ' (documentos sin aprobar)'}
              {otro ? ` (ocupado: ${otro.id} de ${otro.time} a ${otro.end.slice(11, 16)})` : ''}
            </option>
          )
        })}
        {waiting > 0 && (
          <option disabled value="__waiting">
            {waiting} más esperando aprobación de documentos
          </option>
        )}
      </>
    )
  }

  return (
    <div className="assignment">
      <b>Asignación del servicio</b>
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
      <button
        type="button"
        className="secondary"
        disabled={busy}
        onClick={() => onSave(driverId, withVehicle ? vehicleId : '')}
      >
        {busy ? 'Guardando…' : 'Guardar asignación'}
      </button>
    </div>
  )
}
