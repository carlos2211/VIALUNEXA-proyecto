import { BookingBoard } from '../../components/BookingBoard'
import { BookingCard } from '../../components/BookingCard'
import { CodeLookup } from '../../components/CodeLookup'
import { SupportButton } from '../../components/Support'
import { useAppData } from '../../context/AppDataContext'
import { useAuth } from '../../context/AuthContext'
import { useAction } from '../../hooks/useAction'
import type { Booking } from '../../types'

interface Props {
  hidden: boolean
  /** Código de la reserva recién creada, para destacarla */
  justCreated: string
  onNew: () => void
}

export function DashboardView({ hidden, justCreated, onNew }: Props) {
  // reservas-service entrega solo las reservas del cliente conectado
  const { bookings: mine, fleet, loading, setBookingStatus } = useAppData()
  const { user } = useAuth()
  const { busy, run } = useAction()

  function cancel(b: Booking) {
    if (!confirm(`¿Cancelar la solicitud ${b.id} del ${b.date} a las ${b.time}?`)) return
    run(() => setBookingStatus(b, 'Cancelada'), 'Solicitud cancelada.')
  }

  return (
    <section id="dashboard" className={hidden ? 'hidden' : undefined}>
      <div className="card">
        <h2>Hola, {user?.name.split(' ')[0]} 👋</h2>
        {justCreated && mine.some(b => b.id === justCreated) ? (
          <div className="success-box">
            ✅ Solicitud enviada. Quedará pendiente hasta que la confirmemos. Código de tu reserva:
            <code>{justCreated}</code>
          </div>
        ) : (
          <p className="hint">Aquí puedes seguir el estado de tus solicitudes y ver el conductor asignado.</p>
        )}
        <button type="button" className="primary full" onClick={onNew}>
          Cotizar un nuevo viaje
        </button>
      </div>

      <CodeLookup hint="Ingresa el código que recibiste al enviar la solicitud (por ejemplo, RC-M1ABC2D) para ver su estado y detalle." />

      <BookingBoard
        bookings={mine}
        renderCard={b => (
          <BookingCard key={b.id} booking={b} fleet={fleet} collapsible defaultOpen={b.id === justCreated}>
            <SupportButton booking={b} />
            {(b.status === 'Pendiente' || b.status === 'Confirmada') && (
              <button type="button" className="secondary full" onClick={() => cancel(b)} disabled={busy}>
                Cancelar solicitud
              </button>
            )}
          </BookingCard>
        )}
        emptyActive={loading ? 'Cargando tus solicitudes…' : 'No tienes solicitudes en proceso.'}
      />
    </section>
  )
}
