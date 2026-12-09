import { useId, useState, type ReactNode } from 'react'

/** Solicitudes por página */
export const PAGE_SIZE = 20

interface Props<T> {
  items: T[]
  render: (item: T) => ReactNode
  /** Nombre de la lista para los lectores de pantalla */
  label: string
}

/** Muestra la lista de a 20 elementos, con flechas para cambiar de página. */
export function Paged<T>({ items, render, label }: Props<T>) {
  const [page, setPage] = useState(0)
  const id = useId()
  const pages = Math.max(1, Math.ceil(items.length / PAGE_SIZE))
  // si la lista se achica (por ejemplo, al refrescar), no quedar en una página vacía
  const current = Math.min(page, pages - 1)
  const from = current * PAGE_SIZE

  const go = (p: number) => {
    setPage(p)
    // volver al inicio de la lista, no al final de la página anterior
    document.getElementById(id)?.closest('.card')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  return (
    <>
      {items.slice(from, from + PAGE_SIZE).map(render)}
      {pages > 1 && (
        <nav className="pager" id={id} aria-label={`Páginas de ${label}`}>
          <button type="button" className="secondary" onClick={() => go(current - 1)} disabled={current === 0} aria-label="Página anterior">
            ←
          </button>
          <span aria-live="polite">
            Página {current + 1} de {pages} · {from + 1}–{Math.min(from + PAGE_SIZE, items.length)} de {items.length}
          </span>
          <button type="button" className="secondary" onClick={() => go(current + 1)} disabled={current === pages - 1} aria-label="Página siguiente">
            →
          </button>
        </nav>
      )}
    </>
  )
}
