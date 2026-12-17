import type { ReactNode } from 'react'
import { ALL_STATUSES, modeLabel, STAGES } from '../lib/constants'
import { money } from '../lib/format'
import type { Booking, BookingStatus, Fleet } from '../types'
import { AssignmentEditor, AssignmentSummary, ReassignmentHistory } from './Assignment'

interface AdminActions {
  onStatus: (status: BookingStatus) => void
  onAssign: (driverId: string, vehicleId: string, reason?: string) => void
  /** Todas las reservas (para avisar traslapes de horario al asignar) */
  bookings: Booking[]
  /** Hay una operación en curso: los botones se desactivan */
  busy: boolean
}

interface Props {
  booking: Booking
  fleet: Fleet
  /** Si se entrega, la tarjeta muestra datos del cliente y acciones de administración */
  admin?: AdminActions
  /** Contenido adicional al final de la tarjeta (p. ej. acciones del conductor) */
  children?: ReactNode
  /** Muestra solo un resumen; el detalle se despliega al hacer clic */
  collapsible?: boolean
  /** Con `collapsible`: si parte desplegada */
  defaultOpen?: boolean
  /** Con `collapsible`: línea adicional del resumen (p. ej. datos del pasajero para el conductor) */
  summaryExtra?: ReactNode
}

export function BookingCard({ booking: b, fleet, admin, children, collapsible, defaultOpen, summaryExtra }: Props) {
  const statusClass = b.status.toLowerCase().replace(' ', '-')
  const stageIndex = STAGES.indexOf(b.status)

  const top = (
    <div className="reservation-top">
      <div>
        <strong>{b.id}</strong>
        <div className="hint">
          {b.service} · {modeLabel(b.mode)}
        </div>
      </div>
      <span className={`status ${statusClass}`}>{b.status}</span>
    </div>
  )

  const body = (
    <>
      <div className="steps">
        {b.status === 'Cancelada' ? (
          <span className="step">Solicitud cancelada</span>
        ) : (
          STAGES.map((s, i) => (
            <span key={s} className={`step${i <= stageIndex ? ' done' : ''}`}>
              {s}
            </span>
          ))
        )}
      </div>
      <p>
        <b>{b.origin}</b> → <b>{b.destination}</b>
      </p>
      <div className="line">
        <span>Fecha y hora</span>
        <strong>
          {b.date} · {b.time}
        </strong>
      </div>
      <div className="line">
        <span>Trayecto y espera</span>
        <strong>
          {b.km} km · {b.wait} min
        </strong>
      </div>
      <div className="line">
        <span>Cotización referencial</span>
        <strong>{money(b.price)}</strong>
      </div>
      <AssignmentSummary booking={b} fleet={fleet} />
      <ReassignmentHistory booking={b} fleet={fleet} />
      {admin && (
        <>
          <p className="hint">
            Cliente: {b.name} · {b.phone}
            {b.email ? ' · ' + b.email : ''}
          </p>
          <p className="hint">Notas: {b.notes || 'Sin indicaciones'}</p>
          <div className="actions">
            {/* un viaje cerrado ya no se reasigna */}
            {!['Finalizada', 'Cancelada'].includes(b.status) && (
              <AssignmentEditor
                // al cambiar la asignación en el servidor, el editor parte de los valores nuevos
                key={`${b.driverId}-${b.vehicleId}`}
                booking={b}
                fleet={fleet}
                bookings={admin.bookings}
                busy={admin.busy}
                onSave={admin.onAssign}
              />
            )}
            {ALL_STATUSES.filter(s => s !== b.status).map(s => (
              <button key={s} type="button" className="secondary" disabled={admin.busy} onClick={() => admin.onStatus(s)}>
                {s}
              </button>
            ))}
          </div>
        </>
      )}
      {children}
    </>
  )

  if (collapsible)
    return (
      <details className="reservation res-collapsible" open={defaultOpen}>
        <summary>
          {top}
          <div className="res-summary">
            <span>
              📅 {b.date} · {b.time}
            </span>
            <span className="res-route">
              {b.origin} → {b.destination}
            </span>
            <strong>{money(b.price)}</strong>
          </div>
          {admin && (
            // Para el admin: quién pidió el viaje y si falta asignar conductor
            <div className="res-summary res-admin">
              <span>👤 {b.name}</span>
              {!['Finalizada', 'Cancelada'].includes(b.status) &&
                (b.driverId ? (
                  <span className="res-ok">✓ Conductor asignado</span>
                ) : (
                  <span className="res-warn">⚠ Sin conductor</span>
                ))}
            </div>
          )}
          {summaryExtra && <div className="res-summary res-admin">{summaryExtra}</div>}
          <span className="res-toggle" aria-hidden="true" />
        </summary>
        {body}
      </details>
    )

  return (
    <div className="reservation">
      {top}
      {body}
    </div>
  )
}
