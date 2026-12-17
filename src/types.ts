export type Role = 'admin' | 'conductor' | 'cliente'

export type View =
  // cliente
  | 'book' | 'dashboard' | 'profile'
  // conductor
  | 'driver' | 'services'
  // admin
  | 'admin' | 'support' | 'fleet' | 'rates'

export interface User {
  id: string
  role: Role
  name: string
  email: string
  phone: string
  /** Fecha de registro (ISO) */
  created: string
}

export type Mode = 'vehiculo' | 'conductor'
export type Trip = 'ida' | 'vuelta'

export type BookingStatus = 'Pendiente' | 'Confirmada' | 'En curso' | 'Finalizada' | 'Cancelada'

export interface Booking {
  /** Código visible de la reserva (RC-XXXXXXX) */
  id: string
  /** Id interno en reservas-service (para llamar a la API) */
  apiId: number
  created: string
  service: string
  mode: Mode
  date: string
  time: string
  /** Inicio y término estimado del servicio (ISO local, incluida la espera): se usan para detectar traslapes */
  start: string
  end: string
  origin: string
  destination: string
  trip: Trip
  wait: number
  km: number
  passengers: number
  name: string
  phone: string
  email: string
  notes: string
  price: number
  status: BookingStatus
  driverId: string
  vehicleId: string
  /** Cliente que creó la solicitud */
  userId?: string
  /** Reemplazos de conductor o vehículo, del más antiguo al más reciente (F09) */
  reassignments: Reassignment[]
}

/** Cambio del conductor o vehículo de un viaje ya asignado */
export interface Reassignment {
  date: string
  /** Estado de la reserva al momento del cambio (En curso = reemplazo de emergencia) */
  status: BookingStatus
  fromDriver: string
  fromVehicle: string
  toDriver: string
  toVehicle: string
  reason: string
}

/** Datos para solicitar un viaje (el precio lo recalcula el servidor) */
export interface NewBooking {
  /** Id del tipo de servicio en catalogo-service */
  serviceId: number
  mode: Mode
  date: string
  time: string
  origin: string
  destination: string
  trip: Trip
  /** Kilómetros solo ida */
  km: number
  wait: number
  passengers: number
  name: string
  phone: string
  email: string
  notes: string
}

/** Tipo de servicio del catálogo (Horas médicas, Aeropuerto, …) */
export interface ServiceType {
  id: number
  name: string
  icon: string
}

export type FleetKind = 'driver' | 'vehicle'

export interface FleetEntry {
  id: string
  name: string
  detail: string
  /** Ruta de la foto en flota-service (se descarga con el token), o '' si no tiene */
  photo: string
  kind: FleetKind
  plate?: string
  /** Cuenta de conductor dueña del registro (si lo creó el propio conductor) */
  userId?: string
  phone?: string
  /** Clase de licencia de conducir (conductores) */
  license?: string
  /** Año del vehículo */
  year?: string
  /** Pasajeros que admite el vehículo */
  capacity?: number
  /** Licencia de conducir (conductores) o permiso de circulación (vehículos) */
  document?: FleetDoc
  /** Revisión del documento por el administrador */
  review?: Review
  /** false si el administrador lo desactivó (no se le pueden asignar viajes) */
  active?: boolean
}

/** Documento guardado en flota-service (el archivo se descarga con la sesión del usuario) */
export interface FleetDoc {
  /** Id del documento en flota-service */
  id: number
  uploaded: string
  name?: string
  type?: string
}

export type ReviewStatus = 'Pendiente' | 'Aprobado' | 'Rechazado'

export interface Review {
  status: ReviewStatus
  /** Motivo del rechazo (visible para el conductor) */
  note: string
  date: string
}

export interface Fleet {
  drivers: FleetEntry[]
  vehicles: FleetEntry[]
}

export interface RatesConfig {
  vehicleBase: number
  vehicleKm: number
  driverBase: number
  driverKm: number
  wait: number
}

export type TicketStatus = 'Abierto' | 'En revisión' | 'Resuelto'

/** Caso de soporte asociado a un viaje, creado por el cliente o el conductor */
export interface SupportTicket {
  /** Código visible del caso (SP-…) */
  id: string
  /** Id interno en reservas-service */
  apiId: number
  created: string
  /** Código de la reserva (RC-…) */
  bookingId: string
  userId: string
  role: Exclude<Role, 'admin'>
  name: string
  phone: string
  category: string
  /** Urgencia indicada por quien reporta */
  urgent: boolean
  message: string
  /** Objeto olvidado/encontrado o estado del vehículo, según la categoría */
  extra: string
  /** Pregunta a la que responde `extra` */
  extraLabel: string
  status: TicketStatus
  /** Respuesta del administrador, visible para quien reportó */
  reply: string
}
