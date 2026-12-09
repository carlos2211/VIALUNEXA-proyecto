/**
 * Cliente HTTP del API Gateway de VIALUNEXA.
 * Todas las llamadas del frontend al backend pasan por aquí: agrega el token de sesión (JWT),
 * convierte los errores de la API (ProblemDetail) en mensajes legibles y avisa si la sesión venció.
 */

export const API_URL = (import.meta.env.VITE_API_URL ?? 'http://localhost:8090').replace(/\/$/, '')

const TOKEN_KEY = 'vialunexa_token'

export function getToken(): string {
  try {
    return localStorage.getItem(TOKEN_KEY) ?? ''
  } catch {
    return ''
  }
}

export function setToken(token: string) {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token)
    else localStorage.removeItem(TOKEN_KEY)
  } catch {
    /* almacenamiento bloqueado: la sesión dura solo mientras la página esté abierta */
  }
}

/** Error de la API con el mensaje para mostrar y, si los hay, los errores por campo */
export class ApiError extends Error {
  status: number
  campos: Record<string, string>

  constructor(status: number, message: string, campos: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.campos = campos
  }
}

/** Mensaje para mostrar: el primer error de campo si lo hay, si no el detalle general */
export const errorMsg = (e: unknown) =>
  e instanceof ApiError ? (Object.values(e.campos ?? {})[0] ?? e.message) : 'Ocurrió un error. Intenta nuevamente.'

let onSesionVencida: () => void = () => {}

/** El AuthContext registra qué hacer si el token venció (cerrar sesión) */
export function alVencerSesion(fn: () => void) {
  onSesionVencida = fn
}

const MENSAJES: Record<number, string> = {
  401: 'Tu sesión venció. Vuelve a ingresar.',
  403: 'No tienes permiso para esta acción.',
  404: 'No se encontró lo que buscas.',
  503: 'Un servicio no está disponible en este momento. Intenta nuevamente en unos segundos.',
}

export async function api<T>(metodo: string, ruta: string, body?: unknown, opciones: { form?: FormData } = {}): Promise<T> {
  const headers: Record<string, string> = {}
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'

  let res: Response
  try {
    res = await fetch(API_URL + ruta, {
      method: metodo,
      headers,
      body: opciones.form ?? (body !== undefined ? JSON.stringify(body) : undefined),
    })
  } catch {
    throw new ApiError(0, 'No hay conexión con el servidor. Revisa tu internet e intenta nuevamente.')
  }

  if (res.status === 204) return undefined as T
  const texto = await res.text()
  let datos: unknown = null
  try {
    datos = texto ? JSON.parse(texto) : null
  } catch {
    datos = null
  }

  if (!res.ok) {
    const p = (datos ?? {}) as { detail?: string; errores?: Record<string, string> }
    // 401 con token: la sesión venció o el servicio de usuarios se reinició
    if (res.status === 401 && token && !ruta.startsWith('/api/auth/')) onSesionVencida()
    throw new ApiError(res.status, p.detail || MENSAJES[res.status] || 'Ocurrió un error. Intenta nuevamente.', p.errores)
  }
  return datos as T
}

/** Descarga un archivo protegido (p. ej. un documento) y devuelve una URL local para mostrarlo */
export async function archivoProtegido(ruta: string): Promise<{ url: string; tipo: string }> {
  const res = await fetch(API_URL + ruta, { headers: { Authorization: `Bearer ${getToken()}` } })
  if (!res.ok) throw new ApiError(res.status, MENSAJES[res.status] || 'No fue posible abrir el archivo.')
  const blob = await res.blob()
  return { url: URL.createObjectURL(blob), tipo: blob.type }
}

export const get = <T>(ruta: string) => api<T>('GET', ruta)
export const post = <T>(ruta: string, body?: unknown) => api<T>('POST', ruta, body ?? {})
export const put = <T>(ruta: string, body: unknown) => api<T>('PUT', ruta, body)
export const patch = <T>(ruta: string, body: unknown) => api<T>('PATCH', ruta, body)
export const del = <T>(ruta: string) => api<T>('DELETE', ruta)
