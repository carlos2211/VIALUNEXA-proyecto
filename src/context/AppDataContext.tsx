import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react'
import { api, ApiError, del, get, patch, post, put } from '../lib/api'
import {
  aBooking,
  aConfig,
  aFlota,
  aFlotaPublica,
  aServicio,
  aTicket,
  type ConductorApi,
  type ReservaApi,
  type ResumenConductorApi,
  type TarifaApi,
  type TicketApi,
  type TipoServicioApi,
} from '../lib/backend'
import { DEFAULT_RATES } from '../lib/constants'
import { compressPhoto } from '../lib/images'
import type {
  Booking,
  BookingStatus,
  Fleet,
  FleetEntry,
  NewBooking,
  RatesConfig,
  ServiceType,
  SupportTicket,
  TicketStatus,
  User,
} from '../types'
import { useAuth } from './AuthContext'
import { useToast } from './ToastContext'

/**
 * Datos de la aplicación, leídos y guardados en los microservicios a través del API Gateway.
 * Cada perfil carga solo lo que le corresponde (el servidor además lo restringe con el JWT).
 * Las operaciones lanzan ApiError si el servidor las rechaza: las pantallas muestran el mensaje.
 */

export interface DriverInput {
  name: string
  phone: string
  license: string
  detail: string
}

export interface VehicleInput {
  name: string
  plate: string
  year: number
  capacity: number
  detail: string
}

export interface TicketInput {
  booking: Booking
  category: string
  urgent: boolean
  message: string
  extra: string
  extraLabel: string
}

interface AppData {
  /** true durante la primera carga de datos del usuario conectado */
  loading: boolean
  bookings: Booking[]
  fleet: Fleet
  config: RatesConfig
  tickets: SupportTicket[]
  services: ServiceType[]
  /** Vuelve a leer todo desde el servidor */
  refresh: () => Promise<void>
  createBooking: (b: NewBooking) => Promise<Booking>
  setBookingStatus: (b: Booking, status: BookingStatus) => Promise<void>
  /** driverId vacío quita la asignación; reason es obligatorio para reemplazar en un viaje en curso */
  assign: (b: Booking, driverId: string, vehicleId: string, reason?: string) => Promise<void>
  /** Consulta una reserva por su código (F03); lanza ApiError 404 si no existe o no es visible */
  findByCode: (code: string) => Promise<Booking>
  advanceTrip: (b: Booking, status: BookingStatus) => Promise<void>
  saveRates: (c: RatesConfig) => Promise<void>
  addTicket: (t: TicketInput) => Promise<void>
  updateTicket: (t: SupportTicket, status: TicketStatus, reply?: string) => Promise<void>
  saveMyDriver: (d: DriverInput, licencia?: File | null, foto?: File | null) => Promise<void>
  saveMyVehicle: (v: VehicleInput, permiso?: File | null, foto?: File | null) => Promise<void>
  reviewDocument: (docId: number, approve: boolean, note: string) => Promise<void>
  /** Elimina al conductor con su vehículo y documentos (el servidor lo rechaza si tiene viajes activos) */
  deleteDriver: (driverId: string) => Promise<void>
  /** Desactiva o reactiva un conductor o vehículo (el servidor rechaza desactivar si tiene viajes activos) */
  setFleetActive: (entry: FleetEntry, active: boolean) => Promise<void>
}

const AppDataContext = createContext<AppData | null>(null)

const EMPTY_FLEET: Fleet = { drivers: [], vehicles: [] }

/** Cada cuánto se vuelven a leer los datos con la página visible (nuevas reservas, asignaciones, respuestas) */
const REFRESCO_MS = 30_000

/** Flota a partir de la lista de conductores de flota-service */
function flotaDe(conductores: ConductorApi[]): Fleet {
  const partes = conductores.map(aFlota)
  return { drivers: partes.map(p => p.driver), vehicles: partes.flatMap(p => p.vehicles) }
}

/** Para el cliente: datos públicos del conductor y vehículo asignados a sus reservas */
async function flotaPublica(reservas: ReservaApi[]): Promise<Fleet> {
  const claves = new Map<string, { conductorId: number; vehiculoId: number | null }>()
  for (const r of reservas) {
    if (r.asignacion) claves.set(`${r.asignacion.conductorId}-${r.asignacion.vehiculoId}`, r.asignacion)
  }
  const resumenes = await Promise.all(
    [...claves.values()].map(a =>
      get<ResumenConductorApi>(
        `/api/conductores/${a.conductorId}/resumen${a.vehiculoId != null ? '?vehiculo=' + a.vehiculoId : ''}`,
      ).catch(() => null),
    ),
  )
  const fleet: Fleet = { drivers: [], vehicles: [] }
  for (const r of resumenes) {
    if (!r) continue
    const { driver, vehicle } = aFlotaPublica(r)
    if (!fleet.drivers.some(d => d.id === driver.id)) fleet.drivers.push(driver)
    if (vehicle && !fleet.vehicles.some(v => v.id === vehicle.id)) fleet.vehicles.push(vehicle)
  }
  return fleet
}

/** Ficha del conductor conectado (null si aún no la completa) */
const miFicha = () =>
  get<ConductorApi>('/api/conductores/me').catch(e => {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  })

interface Datos {
  bookings: Booking[]
  fleet: Fleet
  tickets: SupportTicket[]
}

/** Lee lo que corresponde al perfil. Si un servicio falla, el resto se muestra igual. */
async function cargar(u: User, services: ServiceType[]): Promise<{ datos: Partial<Datos>; fallas: number }> {
  let fallas = 0
  const intentar = <T,>(p: Promise<T>) =>
    p.catch(e => {
      // una sesión vencida ya se maneja en api.ts (cierra la sesión)
      if (!(e instanceof ApiError && e.status === 401)) fallas++
      return undefined
    })
  const aBookings = (rs: ReservaApi[] | undefined) => rs?.map(r => aBooking(r, services))
  const tickets = intentar(get<TicketApi[]>('/api/soporte')).then(ts => ts?.map(aTicket))

  if (u.role === 'admin') {
    const [rs, conductores, ts] = await Promise.all([
      intentar(get<ReservaApi[]>('/api/reservas')),
      intentar(get<ConductorApi[]>('/api/conductores')),
      tickets,
    ])
    return { datos: { bookings: aBookings(rs), fleet: conductores && flotaDe(conductores), tickets: ts }, fallas }
  }
  if (u.role === 'conductor') {
    const [ficha, rs, ts] = await Promise.all([
      intentar(miFicha()),
      intentar(get<ReservaApi[]>('/api/servicios-asignados')),
      tickets,
    ])
    const fleet = ficha === undefined ? undefined : ficha ? flotaDe([ficha]) : EMPTY_FLEET
    return { datos: { bookings: aBookings(rs), fleet, tickets: ts }, fallas }
  }
  const [rs, ts] = await Promise.all([intentar(get<ReservaApi[]>('/api/reservas')), tickets])
  const fleet = rs ? await flotaPublica(rs) : undefined
  return { datos: { bookings: aBookings(rs), fleet, tickets: ts }, fallas }
}

export function AppDataProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const toast = useToast()
  const [bookings, setBookings] = useState<Booking[]>([])
  const [fleet, setFleet] = useState<Fleet>(EMPTY_FLEET)
  const [tickets, setTickets] = useState<SupportTicket[]>([])
  const [config, setConfig] = useState<RatesConfig>(DEFAULT_RATES)
  const [services, setServices] = useState<ServiceType[]>([])
  const [loadedFor, setLoadedFor] = useState('')
  const servicesRef = useRef<ServiceType[]>([])

  // Catálogo público (tarifas y tipos de servicio): se lee una vez, con o sin sesión
  const cargarCatalogo = useCallback(async () => {
    const [tarifas, tipos] = await Promise.all([get<TarifaApi[]>('/api/tarifas'), get<TipoServicioApi[]>('/api/servicios')])
    const s = tipos.map(aServicio)
    servicesRef.current = s
    setServices(s)
    setConfig(prev => aConfig(tarifas, prev))
    return s
  }, [])

  const userKey = user ? `${user.id}-${user.role}` : ''

  const refresh = useCallback(
    async (silencioso = false) => {
      if (!user) return
      try {
        const s = servicesRef.current.length ? servicesRef.current : await cargarCatalogo()
        const { datos, fallas } = await cargar(user, s)
        if (datos.bookings) setBookings(datos.bookings)
        if (datos.fleet) setFleet(datos.fleet)
        if (datos.tickets) setTickets(datos.tickets)
        if (fallas && !silencioso) toast('Algunos datos no se pudieron cargar. Intenta nuevamente en unos segundos.', 'error')
      } catch (e) {
        if (!silencioso) toast(e instanceof ApiError ? e.message : 'No hay conexión con el servidor.', 'error')
      }
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [userKey, cargarCatalogo, toast],
  )

  // Al iniciar sesión (o cambiar de usuario) se descartan los datos anteriores y se cargan los nuevos
  useEffect(() => {
    setBookings([])
    setFleet(EMPTY_FLEET)
    setTickets([])
    if (!userKey) {
      setLoadedFor('')
      cargarCatalogo().catch(() => {})
      return
    }
    let vigente = true
    refresh().finally(() => vigente && setLoadedFor(userKey))
    // Actualización periódica mientras la página está visible, y al volver a ella
    const tick = () => document.visibilityState === 'visible' && refresh(true)
    const timer = window.setInterval(tick, REFRESCO_MS)
    document.addEventListener('visibilitychange', tick)
    return () => {
      vigente = false
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', tick)
    }
  }, [userKey, refresh, cargarCatalogo])

  const conServicios = (r: ReservaApi) => aBooking(r, servicesRef.current)
  const reemplazar = (r: ReservaApi) => {
    const b = conServicios(r)
    setBookings(list => list.map(x => (x.apiId === b.apiId ? b : x)))
    return b
  }

  const value: AppData = {
    loading: !!userKey && loadedFor !== userKey,
    bookings,
    fleet,
    config,
    tickets,
    services,
    refresh: () => refresh(),

    createBooking: async nb => {
      const r = await post<ReservaApi>('/api/reservas', {
        tipoServicioId: nb.serviceId,
        modalidad: nb.mode,
        fecha: nb.date,
        hora: nb.time,
        origen: nb.origin,
        destino: nb.destination,
        trayecto: nb.trip,
        km: nb.km,
        minutosEspera: nb.wait,
        pasajeros: nb.passengers,
        contactoNombre: nb.name,
        contactoTelefono: nb.phone,
        contactoEmail: nb.email || null,
        notas: nb.notes || null,
      })
      const b = conServicios(r)
      setBookings(list => [b, ...list])
      return b
    },

    setBookingStatus: async (b, status) => {
      reemplazar(await patch<ReservaApi>(`/api/reservas/${b.apiId}/estado`, { estado: status }))
    },

    assign: async (b, driverId, vehicleId, reason) => {
      const r = driverId
        ? await post<ReservaApi>(`/api/reservas/${b.apiId}/asignacion`, {
            conductorId: Number(driverId),
            vehiculoId: vehicleId ? Number(vehicleId) : null,
            motivo: reason?.trim() || null,
          })
        : await del<ReservaApi>(`/api/reservas/${b.apiId}/asignacion`)
      reemplazar(r)
    },

    findByCode: async code =>
      conServicios(await get<ReservaApi>(`/api/reservas/codigo/${encodeURIComponent(code.trim().toUpperCase())}`)),

    advanceTrip: async (b, status) => {
      reemplazar(await patch<ReservaApi>(`/api/servicios-asignados/${b.apiId}/estado`, { estado: status }))
    },

    saveRates: async c => {
      await post<TarifaApi>('/api/tarifas', {
        modalidad: 'vehiculo',
        tarifaBase: c.vehicleBase,
        valorKm: c.vehicleKm,
        valorHoraEspera: c.wait,
      })
      await post<TarifaApi>('/api/tarifas', {
        modalidad: 'conductor',
        tarifaBase: c.driverBase,
        valorKm: c.driverKm,
        valorHoraEspera: c.wait,
      })
      setConfig(prev => ({ ...prev, ...c }))
    },

    addTicket: async t => {
      const creado = await post<TicketApi>('/api/soporte', {
        reservaId: t.booking.apiId,
        categoria: t.category,
        urgente: t.urgent,
        mensaje: t.message,
        extraLabel: t.extraLabel || null,
        extra: t.extra || null,
      })
      setTickets(list => [aTicket(creado), ...list])
    },

    updateTicket: async (t, status, reply) => {
      const r = aTicket(await patch<TicketApi>(`/api/soporte/${t.apiId}`, { estado: status, respuesta: reply ?? null }))
      setTickets(list => list.map(x => (x.apiId === r.apiId ? r : x)))
    },

    saveMyDriver: async (d, licencia, foto) => {
      await put<ConductorApi>('/api/conductores/me', {
        nombre: d.name,
        telefono: d.phone,
        claseLicencia: d.license,
        descripcion: d.detail || null,
      })
      if (licencia) await subirDocumento('licencia_conducir', licencia)
      if (foto) await subirFoto('/api/conductores/me/foto', foto)
      const ficha = await miFicha()
      setFleet(ficha ? flotaDe([ficha]) : EMPTY_FLEET)
    },

    saveMyVehicle: async (v, permiso, foto) => {
      await put('/api/vehiculos/me', {
        marcaModelo: v.name,
        patente: v.plate,
        anio: v.year,
        capacidad: v.capacity,
        descripcion: v.detail || null,
      })
      if (permiso) await subirDocumento('permiso_circulacion', permiso)
      if (foto) await subirFoto('/api/vehiculos/me/foto', foto)
      const ficha = await miFicha()
      setFleet(ficha ? flotaDe([ficha]) : EMPTY_FLEET)
    },

    reviewDocument: async (docId, approve, note) => {
      await patch(`/api/documentos/${docId}/revision`, { aprobado: approve, nota: note || null })
      setFleet(flotaDe(await get<ConductorApi[]>('/api/conductores')))
    },

    deleteDriver: async driverId => {
      await del(`/api/conductores/${driverId}`)
      setFleet(flotaDe(await get<ConductorApi[]>('/api/conductores')))
    },

    setFleetActive: async (entry, active) => {
      await patch(`/api/${entry.kind === 'driver' ? 'conductores' : 'vehiculos'}/${entry.id}/activo`, { activo: active })
      setFleet(flotaDe(await get<ConductorApi[]>('/api/conductores')))
    },
  }

  return <AppDataContext.Provider value={value}>{children}</AppDataContext.Provider>
}

/** Sube la foto comprimida (CP-CON-02); flota-service la guarda en S3 con copia en la base de datos */
async function subirFoto(ruta: string, archivo: File) {
  const form = new FormData()
  form.append('archivo', await compressPhoto(archivo))
  return api('PUT', ruta, undefined, { form })
}

function subirDocumento(tipo: 'licencia_conducir' | 'permiso_circulacion', archivo: File) {
  const form = new FormData()
  form.append('tipo', tipo)
  form.append('archivo', archivo)
  return api('POST', '/api/documentos', undefined, { form })
}

export function useAppData() {
  const ctx = useContext(AppDataContext)
  if (!ctx) throw Error('useAppData debe usarse dentro de <AppDataProvider>')
  return ctx
}
