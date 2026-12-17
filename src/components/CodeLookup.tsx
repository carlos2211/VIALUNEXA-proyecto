import { useState, type FormEvent } from 'react'
import { useAppData } from '../context/AppDataContext'
import { errorMsg } from '../lib/api'
import { bookingIdCheck } from '../lib/validators'
import type { Booking } from '../types'
import { BookingCard } from './BookingCard'

/**
 * Consulta del estado de una reserva por su código (F03, CP-CLI-06). El servidor solo la muestra a quien
 * corresponde (su cliente, el conductor asignado o el administrador); si no, responde «Reserva no encontrada».
 */
export function CodeLookup({ hint }: { hint: string }) {
  const { findByCode, fleet } = useAppData()
  const [code, setCode] = useState('')
  const [found, setFound] = useState<Booking | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const clean = code.trim().toUpperCase()
    const formato = bookingIdCheck(clean)
    setFound(null)
    if (formato) return setError(formato)
    setError('')
    setLoading(true)
    try {
      setFound(await findByCode(clean))
    } catch (err) {
      setError(errorMsg(err))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="card">
      <h2>Consultar por código</h2>
      <p className="hint">{hint}</p>
      <form className="lookup" onSubmit={submit} noValidate>
        <div className="field">
          <label htmlFor="lookup-code">Código de reserva</label>
          <input
            id="lookup-code"
            value={code}
            placeholder="RC-XXXXXXX"
            maxLength={15}
            autoComplete="off"
            onChange={e => setCode(e.target.value.toUpperCase())}
            aria-invalid={!!error}
            aria-describedby={error ? 'lookup-error' : undefined}
          />
        </div>
        <button type="submit" className="secondary" disabled={loading || !code.trim()}>
          {loading ? 'Buscando…' : '🔎 Consultar'}
        </button>
      </form>
      {error && (
        <p id="lookup-error" className="hint danger-text" role="alert">
          {error}
        </p>
      )}
      {found && (
        <div className="lookup-result">
          <BookingCard booking={found} fleet={fleet} />
          <button type="button" className="secondary" onClick={() => setFound(null)}>
            Cerrar
          </button>
        </div>
      )}
    </div>
  )
}
