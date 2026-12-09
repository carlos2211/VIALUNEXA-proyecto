import { useRef, useState } from 'react'
import { useToast } from '../context/ToastContext'
import { errorMsg } from '../lib/api'

/**
 * Ejecuta una operación contra el servidor: evita el doble clic mientras espera la respuesta
 * y muestra el resultado (mensaje de éxito o el error que devolvió la API).
 */
export function useAction() {
  const toast = useToast()
  const [busy, setBusy] = useState(false)
  const running = useRef(false)

  async function run(fn: () => Promise<unknown>, success?: string): Promise<boolean> {
    if (running.current) return false
    running.current = true
    setBusy(true)
    try {
      await fn()
      if (success) toast(success, 'success')
      return true
    } catch (e) {
      toast(errorMsg(e), 'error')
      return false
    } finally {
      running.current = false
      setBusy(false)
    }
  }

  return { busy, run }
}
