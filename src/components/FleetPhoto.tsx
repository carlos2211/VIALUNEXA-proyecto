import { useEffect, useState } from 'react'
import { archivoProtegido } from '../lib/api'
import type { FleetEntry } from '../types'

/** Fotos ya descargadas (la ruta lleva versión: si la foto cambia, cambia la ruta) */
const cache = new Map<string, Promise<string>>()

/** Descarga la foto con el token de la sesión (el navegador no lo envía en un <img src>) */
function useProtectedImage(path: string) {
  const [url, setUrl] = useState('')
  useEffect(() => {
    if (!path.startsWith('/api/')) return
    let vigente = true
    let promesa = cache.get(path)
    if (!promesa) {
      promesa = archivoProtegido(path).then(r => r.url)
      cache.set(path, promesa)
      promesa.catch(() => cache.delete(path))
    }
    promesa.then(u => vigente && setUrl(u)).catch(() => vigente && setUrl(''))
    return () => {
      vigente = false
    }
  }, [path])
  return path.startsWith('/api/') ? url : path
}

export function FleetPhoto({ entry, className = 'fleetphoto' }: { entry: FleetEntry; className?: string }) {
  const src = useProtectedImage(entry.photo)
  if (src) return <img className={className} src={src} alt={`Fotografía de ${entry.name}`} />
  return <div className="photo-placeholder">{entry.kind === 'vehicle' ? '🚘' : '👤'}</div>
}

export function Plate({ entry }: { entry: FleetEntry }) {
  if (!entry.plate) return null
  return (
    <>
      <span className="plate">{entry.plate}</span>{' '}
    </>
  )
}
