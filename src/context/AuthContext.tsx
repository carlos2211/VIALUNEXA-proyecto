import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react'
import { alVencerSesion, ApiError, errorMsg, get, getToken, patch, post, setToken } from '../lib/api'
import { aUsuario, type SesionApi, type UsuarioApi } from '../lib/backend'
import type { Role, User } from '../types'
import { useToast } from './ToastContext'

/**
 * Sesión del usuario contra usuarios-service (a través del API Gateway).
 * El servidor valida la contraseña y entrega un JWT firmado; el navegador solo guarda ese token.
 */

/** Cuentas de prueba creadas por usuarios-service al iniciar (DEMO_DATA=true) */
export const DEMO_ACCOUNTS = [
  // En producción la contraseña del administrador se define con ADMIN_PASSWORD y no se publica
  ...(import.meta.env.DEV ? [{ role: 'Administrador', email: 'admin@vialunexa.cl', password: 'admin123' }] : []),
  { role: 'Conductor', email: 'conductor@vialunexa.cl', password: 'conductor123' },
  { role: 'Cliente', email: 'cliente@vialunexa.cl', password: 'cliente123' },
]

export interface RegisterInput {
  role: Exclude<Role, 'admin'>
  name: string
  email: string
  phone: string
  password: string
}

interface Auth {
  user: User | null
  /** true mientras se recupera la sesión guardada al abrir la página */
  restoring: boolean
  /** Devuelve '' si todo salió bien, o el mensaje de error */
  login: (email: string, password: string) => Promise<string>
  register: (input: RegisterInput) => Promise<string>
  logout: () => void
  /** Devuelve '' si todo salió bien, o el mensaje de error */
  updateProfile: (patch: Pick<User, 'name' | 'phone'>) => Promise<string>
}

const AuthContext = createContext<Auth | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const toast = useToast()
  const [user, setUser] = useState<User | null>(null)
  const [restoring, setRestoring] = useState(() => !!getToken())

  const logout = useCallback(() => {
    setToken('')
    setUser(null)
  }, [])

  // Si el token vence o el servidor lo rechaza, se cierra la sesión y se avisa una vez
  const conectado = useRef(false)
  useEffect(() => {
    conectado.current = !!user
  }, [user])
  useEffect(() => {
    alVencerSesion(() => {
      setToken('')
      if (conectado.current) toast('Tu sesión venció. Vuelve a ingresar.', 'error')
      conectado.current = false
      setUser(null)
    })
  }, [toast])

  // Al abrir la página con un token guardado se recuperan los datos del usuario
  useEffect(() => {
    if (!getToken()) return
    get<UsuarioApi>('/api/usuarios/me')
      .then(u => setUser(aUsuario(u)))
      .catch(e => {
        if (e instanceof ApiError && e.status === 401) setToken('')
        else toast(errorMsg(e), 'error')
      })
      .finally(() => setRestoring(false))
  }, [toast])

  const startSession = (s: SesionApi) => {
    setToken(s.token)
    setUser(aUsuario(s.usuario))
  }

  const value: Auth = {
    user,
    restoring,
    login: async (email, password) => {
      try {
        startSession(await post<SesionApi>('/api/auth/login', { email, password }))
        return ''
      } catch (e) {
        return e instanceof ApiError && e.status === 401 ? 'Correo o contraseña incorrectos.' : errorMsg(e)
      }
    },
    register: async ({ role, name, email, phone, password }) => {
      try {
        startSession(
          await post<SesionApi>('/api/auth/registro', { rol: role, nombre: name, email, telefono: phone, password }),
        )
        return ''
      } catch (e) {
        return errorMsg(e)
      }
    },
    logout,
    updateProfile: async ({ name, phone }) => {
      try {
        setUser(aUsuario(await patch<UsuarioApi>('/api/usuarios/me', { nombre: name, telefono: phone })))
        return ''
      } catch (e) {
        return errorMsg(e)
      }
    },
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw Error('useAuth debe usarse dentro de <AuthProvider>')
  return ctx
}
