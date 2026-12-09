import { archivoProtegido } from './api'
import type { FleetDoc, FleetEntry, FleetKind, Review } from '../types'

/**
 * Documentos de la flota: licencia de conducir (conductor) y permiso de circulación (vehículo).
 * Se guardan en flota-service y solo los pueden abrir el administrador y el conductor dueño.
 */

export const DOC_LABEL: Record<FleetKind, string> = {
  driver: 'Licencia de conducir',
  vehicle: 'Permiso de circulación',
}

export const DOC_ACCEPT = 'image/jpeg,image/png,image/webp,application/pdf'
export const DOC_HINT = 'Foto legible (JPG, PNG, WEBP) o PDF, de hasta 8 MB.'

const TYPES = ['image/jpeg', 'image/png', 'image/webp', 'application/pdf']
/** Mismo límite que flota-service (spring.servlet.multipart.max-file-size) */
const MAX_SIZE = 8 * 1024 * 1024

export function docCheck(file: File | null | undefined) {
  if (!file) return ''
  if (file.size < 1024) return 'El archivo está vacío o dañado.'
  if (!TYPES.includes(file.type)) return 'Formato no permitido. Usa una foto (JPG, PNG, WEBP) o un PDF.'
  if (file.size > MAX_SIZE) return `El archivo pesa ${(file.size / 1048576).toFixed(1)} MB; el máximo es 8 MB.`
  return ''
}

/** Regla para el campo de archivo: obligatorio solo si el registro aún no tiene documento */
export const docRule = (kind: FleetKind, current?: FleetDoc) => (file: File | null) =>
  !file && !current ? `Adjunta tu ${DOC_LABEL[kind].toLowerCase()}.` : docCheck(file)

export type DocStatus = Review['status'] | 'Sin documento'

export function docStatus(entry: FleetEntry): DocStatus {
  if (entry.review) return entry.review.status
  return entry.document ? 'Pendiente' : 'Sin documento'
}

export const isApproved = (entry: FleetEntry | undefined) => !!entry && docStatus(entry) === 'Aprobado'

export const pendingReview = (entry: FleetEntry) => docStatus(entry) === 'Pendiente'

export const docUrl = (docId: number) => `/api/documentos/${docId}/archivo`

/** Abre el documento en una pestaña nueva (imagen o PDF), descargándolo con la sesión del usuario */
export function openDocument(doc: FleetDoc) {
  // La ventana se abre antes de cualquier espera para que el navegador no la bloquee
  const win = window.open('', '_blank')
  archivoProtegido(docUrl(doc.id))
    .then(({ url }) => {
      if (win) win.location.href = url
      else window.location.assign(url)
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
    })
    .catch(() => {
      win?.close()
      alert('No fue posible abrir el documento. Intenta nuevamente.')
    })
}
