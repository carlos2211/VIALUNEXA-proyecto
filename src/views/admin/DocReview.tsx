import { useEffect, useState } from 'react'
import { DocButton } from '../../components/DocStatus'
import { FleetPhoto, Plate } from '../../components/FleetPhoto'
import { useAppData } from '../../context/AppDataContext'
import { useAction } from '../../hooks/useAction'
import { archivoProtegido } from '../../lib/api'
import { DOC_LABEL, docUrl, openDocument, pendingReview } from '../../lib/documents'
import { safeText } from '../../lib/validators'
import type { FleetDoc, FleetEntry } from '../../types'

const fmtDate = (iso: string) =>
  new Date(iso).toLocaleString('es-CL', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' })

/** Vista previa del documento (solo imágenes; los PDF se abren con el botón) */
function DocThumb({ doc, alt }: { doc: FleetDoc; alt: string }) {
  const [img, setImg] = useState('')
  // se descarga una vez por documento (la lista se refresca cada 30 s con objetos nuevos)
  const docId = doc.id
  useEffect(() => {
    let url = ''
    let vigente = true
    archivoProtegido(docUrl(docId))
      .then(r => {
        url = r.url
        if (vigente && r.tipo.startsWith('image/')) setImg(r.url)
      })
      .catch(() => {})
    return () => {
      vigente = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [docId])
  if (!img) return null
  return (
    <button type="button" className="docthumb" onClick={() => openDocument(doc)} aria-label="Abrir documento en tamaño completo">
      <img src={img} alt={alt} />
    </button>
  )
}

function ReviewItem({ entry }: { entry: FleetEntry }) {
  const { fleet, reviewDocument } = useAppData()
  const { busy, run } = useAction()
  const [rejecting, setRejecting] = useState(false)
  const [note, setNote] = useState('')
  const doc = entry.document!
  // Dueño del registro: para un vehículo se muestra el conductor que lo inscribió
  const owner = entry.kind === 'vehicle' ? fleet.drivers.find(d => d.userId === entry.userId) : undefined
  const noteError = rejecting ? (note.trim().length < 5 ? 'Explica el motivo (mín. 5 caracteres).' : safeText(note)) : ''

  function decide(approve: boolean) {
    if (!approve && noteError) return
    run(
      () => reviewDocument(doc.id, approve, approve ? '' : note.trim()),
      approve ? `${DOC_LABEL[entry.kind]} aprobado.` : 'Documento rechazado; el conductor verá el motivo.',
    )
  }

  return (
    <div className="reviewitem">
      <div className="profile">
        <FleetPhoto entry={entry} />
        <div>
          <b>
            {entry.kind === 'driver' ? '👤 ' : '🚘 '}
            {entry.name}
            {entry.year ? ' ' + entry.year : ''}
          </b>
          <span className="hint">
            <Plate entry={entry} />
            {entry.kind === 'driver'
              ? [entry.license && 'Licencia clase ' + entry.license, entry.phone].filter(Boolean).join(' · ')
              : owner
                ? 'Conductor: ' + owner.name
                : ''}
          </span>
          <span className="hint">
            {DOC_LABEL[entry.kind]} · enviado el {fmtDate(doc.uploaded)}
          </span>
        </div>
      </div>

      <DocThumb doc={doc} alt={`${DOC_LABEL[entry.kind]} de ${entry.name}`} />

      {rejecting && (
        <div className="field">
          <label htmlFor={`note-${entry.kind}-${entry.id}`}>Motivo del rechazo (lo verá el conductor)</label>
          <textarea
            id={`note-${entry.kind}-${entry.id}`}
            value={note}
            maxLength={200}
            onChange={e => setNote(e.target.value)}
            placeholder="Ej.: la foto está borrosa / el permiso está vencido / la clase no coincide"
            className={noteError && note ? 'invalid' : undefined}
          />
          {noteError && note && <div className="error-msg">{noteError}</div>}
        </div>
      )}

      <div className="fleetactions">
        <DocButton doc={doc} />
        {rejecting ? (
          <>
            <button type="button" className="danger" onClick={() => decide(false)} disabled={!!noteError || busy}>
              Confirmar rechazo
            </button>
            <button type="button" className="secondary" onClick={() => setRejecting(false)} disabled={busy}>
              Cancelar
            </button>
          </>
        ) : (
          <>
            <button type="button" className="primary" onClick={() => decide(true)} disabled={busy}>
              ✓ Aprobar
            </button>
            <button type="button" className="secondary" onClick={() => setRejecting(true)} disabled={busy}>
              ✕ Rechazar
            </button>
          </>
        )}
      </div>
    </div>
  )
}

/** Documentos enviados por conductores que esperan la revisión del administrador */
export function DocReview() {
  const { fleet } = useAppData()
  const pending = [...fleet.drivers, ...fleet.vehicles].filter(pendingReview)

  return (
    <div className="card">
      <h2>Documentos por revisar {pending.length > 0 && <span className="status doc-pending">{pending.length}</span>}</h2>
      <p className="hint">
        Un conductor solo puede recibir servicios cuando su licencia está aprobada, y su vehículo solo se puede asignar
        con el permiso de circulación aprobado.
      </p>
      {pending.length ? (
        <div className="reviewgrid">
          {pending.map(x => (
            <ReviewItem key={`${x.kind}-${x.id}-${x.document?.id}`} entry={x} />
          ))}
        </div>
      ) : (
        <div className="empty">No hay documentos pendientes. 🎉</div>
      )}
    </div>
  )
}
