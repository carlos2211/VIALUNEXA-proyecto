/**
 * Respuestas de los microservicios y su conversión a los tipos que usan las pantallas.
 * Mantener la conversión en un solo lugar permite que las vistas no dependan del formato de la API.
 */
import type {
  Booking,
  BookingStatus,
  FleetEntry,
  Mode,
  RatesConfig,
  Review,
  Role,
  ServiceType,
  SupportTicket,
  TicketStatus,
  Trip,
  User,
} from '../types'

// ----------------------------------------------------------------------------- usuarios-service

export interface UsuarioApi {
  id: number
  rol: Role
  nombre: string
  email: string
  telefono: string
  creadoEn: string
}

export interface SesionApi {
  token: string
  expiraEn: string
  usuario: UsuarioApi
}

export const aUsuario = (u: UsuarioApi): User => ({
  id: String(u.id),
  role: u.rol,
  name: u.nombre,
  email: u.email,
  phone: u.telefono,
  created: u.creadoEn,
})

// ----------------------------------------------------------------------------- catalogo-service

export interface TarifaApi {
  id: number
  modalidad: Mode
  tarifaBase: number
  valorKm: number
  valorHoraEspera: number
}

export interface TipoServicioApi {
  id: number
  nombre: string
  icono: string
}

export const aServicio = (s: TipoServicioApi): ServiceType => ({ id: s.id, name: s.nombre, icon: s.icono })

export function aConfig(tarifas: TarifaApi[], anterior: RatesConfig): RatesConfig {
  const v = tarifas.find(t => t.modalidad === 'vehiculo')
  const c = tarifas.find(t => t.modalidad === 'conductor')
  return {
    vehicleBase: v?.tarifaBase ?? anterior.vehicleBase,
    vehicleKm: v?.valorKm ?? anterior.vehicleKm,
    driverBase: c?.tarifaBase ?? anterior.driverBase,
    driverKm: c?.valorKm ?? anterior.driverKm,
    wait: v?.valorHoraEspera ?? c?.valorHoraEspera ?? anterior.wait,
  }
}

// ----------------------------------------------------------------------------- flota-service

export interface EstadoDocumentoApi {
  documentoId: number | null
  estado: 'Pendiente' | 'Aprobado' | 'Rechazado' | 'Sin documento'
  nota: string | null
  subidoEn: string | null
}

export interface VehiculoApi {
  id: number
  conductorId: number | null
  marcaModelo: string
  patente: string
  anio: number
  capacidad: number
  descripcion: string | null
  activo: boolean
  /** Ruta de la foto (con versión) o null */
  foto: string | null
  permiso: EstadoDocumentoApi
}

export interface ConductorApi {
  id: number
  usuarioId: number | null
  nombre: string
  telefono: string | null
  claseLicencia: string
  descripcion: string | null
  activo: boolean
  /** Ruta de la foto (con versión) o null */
  foto: string | null
  licencia: EstadoDocumentoApi
  vehiculos: VehiculoApi[]
}

export interface ResumenConductorApi {
  id: number
  nombre: string
  descripcion: string | null
  foto: string | null
  vehiculo: { id: number; marcaModelo: string; patente: string; anio: number; descripcion: string | null; foto: string | null } | null
}

/** Documento y revisión en el formato de las pantallas (sin documento: ambos indefinidos) */
function documentoDe(e: EstadoDocumentoApi): Pick<FleetEntry, 'document' | 'review'> {
  if (e.estado === 'Sin documento' || e.documentoId == null) return {}
  const fecha = e.subidoEn ?? new Date().toISOString()
  const review: Review = { status: e.estado, note: e.nota ?? '', date: fecha }
  return { document: { id: e.documentoId, uploaded: fecha }, review }
}

/** Un conductor de flota-service → su ficha y sus vehículos */
export function aFlota(c: ConductorApi): { driver: FleetEntry; vehicles: FleetEntry[] } {
  const userId = c.usuarioId == null ? undefined : String(c.usuarioId)
  const driver: FleetEntry = {
    id: String(c.id),
    kind: 'driver',
    name: c.nombre,
    detail: c.descripcion ?? '',
    photo: c.foto ?? '',
    userId,
    phone: c.telefono ?? '',
    license: c.claseLicencia,
    active: c.activo,
    ...documentoDe(c.licencia),
  }
  const vehicles = c.vehiculos.map<FleetEntry>(v => ({
    id: String(v.id),
    kind: 'vehicle',
    name: v.marcaModelo,
    detail: v.descripcion ?? '',
    photo: v.foto ?? '',
    userId,
    plate: v.patente,
    year: String(v.anio),
    capacity: v.capacidad,
    active: v.activo,
    ...documentoDe(v.permiso),
  }))
  return { driver, vehicles }
}

/** Resumen público del conductor asignado (lo que ve el cliente) */
export function aFlotaPublica(r: ResumenConductorApi): { driver: FleetEntry; vehicle?: FleetEntry } {
  const driver: FleetEntry = { id: String(r.id), kind: 'driver', name: r.nombre, detail: r.descripcion ?? '', photo: r.foto ?? '' }
  const v = r.vehiculo
  const vehicle: FleetEntry | undefined = v
    ? { id: String(v.id), kind: 'vehicle', name: v.marcaModelo, detail: v.descripcion ?? '', photo: v.foto ?? '', plate: v.patente, year: String(v.anio) }
    : undefined
  return { driver, vehicle }
}

// ----------------------------------------------------------------------------- reservas-service

export interface ReservaApi {
  id: number
  codigo: string
  clienteId: number
  tipoServicioId: number
  modalidad: Mode
  inicio: string
  finEstimado: string
  origen: string
  destino: string
  trayecto: Trip
  km: number
  minutosEspera: number
  pasajeros: number
  contactoNombre: string
  contactoTelefono: string
  contactoEmail: string | null
  notas: string | null
  precio: number
  estado: BookingStatus
  creadoEn: string
  asignacion: { conductorId: number; vehiculoId: number | null } | null
  reasignaciones: {
    fecha: string
    estadoReserva: BookingStatus
    conductorAnterior: number
    vehiculoAnterior: number | null
    conductorNuevo: number
    vehiculoNuevo: number | null
    motivo: string | null
  }[]
}

export function aBooking(r: ReservaApi, servicios: ServiceType[]): Booking {
  return {
    id: r.codigo,
    apiId: r.id,
    created: r.creadoEn,
    service: servicios.find(s => s.id === r.tipoServicioId)?.name ?? 'Servicio',
    mode: r.modalidad,
    date: r.inicio.slice(0, 10),
    time: r.inicio.slice(11, 16),
    start: r.inicio,
    end: r.finEstimado,
    origin: r.origen,
    destination: r.destino,
    trip: r.trayecto,
    wait: r.minutosEspera,
    km: r.km,
    passengers: r.pasajeros,
    name: r.contactoNombre,
    phone: r.contactoTelefono,
    email: r.contactoEmail ?? '',
    notes: r.notas ?? '',
    price: r.precio,
    status: r.estado,
    driverId: r.asignacion ? String(r.asignacion.conductorId) : '',
    vehicleId: r.asignacion?.vehiculoId != null ? String(r.asignacion.vehiculoId) : '',
    userId: String(r.clienteId),
    reassignments: (r.reasignaciones ?? []).map(x => ({
      date: x.fecha,
      status: x.estadoReserva,
      fromDriver: String(x.conductorAnterior),
      fromVehicle: x.vehiculoAnterior != null ? String(x.vehiculoAnterior) : '',
      toDriver: String(x.conductorNuevo),
      toVehicle: x.vehiculoNuevo != null ? String(x.vehiculoNuevo) : '',
      reason: x.motivo ?? '',
    })),
  }
}

export interface TicketApi {
  id: number
  reservaId: number
  codigoReserva: string
  autorId: number
  rolAutor: 'cliente' | 'conductor'
  autorNombre: string | null
  autorTelefono: string | null
  categoria: string
  urgente: boolean
  mensaje: string
  extraLabel: string | null
  extra: string | null
  estado: TicketStatus
  respuesta: string | null
  creadoEn: string
}

export const aTicket = (t: TicketApi): SupportTicket => ({
  id: 'SP-' + t.id,
  apiId: t.id,
  created: t.creadoEn,
  bookingId: t.codigoReserva,
  userId: String(t.autorId),
  role: t.rolAutor,
  name: t.autorNombre ?? '',
  phone: t.autorTelefono ?? '',
  category: t.categoria,
  urgent: t.urgente,
  message: t.mensaje,
  extra: t.extra ?? '',
  extraLabel: t.extraLabel ?? '',
  status: t.estado,
  reply: t.respuesta ?? '',
})
