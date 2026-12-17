# Arquitectura de VIALUNEXA

> **Este documento reemplaza la sección "Arquitectura" de la Propuesta de Proyecto (semana 2)**,
> que había descartado los microservicios. Según lo que exige la asignatura, el backend se organiza
> en **microservicios Spring Boot detrás de un API Gateway**, con **Oracle Autonomous Database
> (Oracle Cloud)** dividida en un esquema por servicio.
>
> Se mantienen las demás decisiones de la Propuesta: React + TypeScript, Java 21 + Spring Boot,
> Spring Security con JWT y BCrypt, Oracle Cloud, Amazon S3, correo SMTP, Docker y staging en AWS
> con Azure como respaldo.
>
> Última actualización: 07-12-2026 · Grupo 19

## 1. Qué cambia respecto de la Propuesta (semana 2)

| Aspecto | Propuesta semana 2 | Ahora |
|---|---|---|
| Estilo | Cliente-servidor en tres capas, una sola API REST organizada en módulos por dominio | **Microservicios**: un servicio por dominio, cada uno con sus propias capas (controlador → servicio → repositorio) |
| Entrada al backend | Nginx redirige `/api` a la API | Nginx redirige `/api` al **API Gateway**, que enruta a cada servicio |
| Seguridad | Filtro de Spring Security en la API | El **gateway** valida el JWT y **cada servicio** vuelve a verificar el rol (seguridad por diseño) |
| Datos | Un esquema por ambiente (desarrollo y pruebas) | **Un esquema por servicio** en cada ambiente; ningún servicio lee las tablas de otro |
| Despliegue | Dos contenedores (Nginx + API) en EC2 | Un contenedor por servicio (Nginx, gateway y 4 servicios) en EC2 con Docker Compose; cada uno se publica por separado |

**Cómo se abordan las desventajas que se señalaron en la semana 2** (más despliegues, costo y
complejidad):

- **Cuatro servicios de negocio, no más:** cada uno agrupa un dominio completo, para que el trabajo
  sea abordable por tres personas en las semanas 6 a 8.
- **Una sola base Oracle Autonomous**, con esquemas separados, en vez de una base por servicio:
  se mantiene la capa gratuita.
- **Despliegue automatizado:** cada servicio tiene su Dockerfile y su pipeline de CI, por lo que
  agregar un servicio no suma trabajo manual.
- **Memoria acotada:** cada JVM se limita a ~256 MB, y el staging en EC2 pasa de 1–2 GB a 4 GB de
  RAM (ver sección 6).

## 2. Vista general

```mermaid
flowchart LR
  U["👤 Cliente · Conductor · Admin<br/>(navegador / celular)"] --> WEB["Frontend<br/>React + nginx"]
  WEB -->|"HTTPS · JSON · JWT"| GW["api-gateway<br/>Spring Cloud Gateway"]

  GW -->|"/api/auth"| USR["usuarios-service"]
  GW -->|"/api/tarifas, /api/servicios"| CAT["catalogo-service"]
  GW -->|"/api/conductores, /api/vehiculos,<br/>/api/documentos"| FLO["flota-service"]
  GW -->|"/api/cotizaciones, /api/reservas,<br/>/api/servicios-asignados, /api/soporte"| RES["reservas-service"]

  RES -->|"tarifa vigente"| CAT
  RES -->|"¿conductor y vehículo habilitados?"| FLO
  RES -.->|"adaptador"| RUTAS[("API de rutas")]
  RES -.->|"adaptador"| SMTP[("Correo SMTP")]
  FLO -.->|"adaptador"| S3[("Amazon S3")]

  subgraph ORACLE["Oracle Autonomous Database · Oracle Cloud"]
    DB1[("USUARIOS")]
    DB2[("CATALOGO")]
    DB3[("FLOTA")]
    DB4[("RESERVAS")]
  end
  USR --- DB1
  CAT --- DB2
  FLO --- DB3
  RES --- DB4
```

## 3. Servicios y responsabilidades

| Servicio | Responsabilidad | Funciones | Datos propios (esquema) | Responsable sugerido |
|---|---|---|---|---|
| **api-gateway** | Punto único de entrada: enruta, valida el JWT, aplica CORS y limita peticiones | — | — | Carlos (seguridad y despliegue) |
| **usuarios-service** | Registro, inicio de sesión, contraseñas con BCrypt, emisión de JWT, roles y perfil | Inicio de sesión y perfiles | `USUARIO` | Carlos |
| **catalogo-service** | Tarifas configurables con historial y tipos de servicio | F07 | `TARIFA`, `TIPO_SERVICIO` | Alberto (backend) |
| **flota-service** | Conductores, vehículos, documentos (licencia y permiso de circulación en S3), revisión y **habilitación** | F04, F05 | `CONDUCTOR`, `VEHICULO`, `DOCUMENTO` | Enzo, con apoyo de Alberto |
| **reservas-service** | Cotización, reservas (con la cantidad de pasajeros), **asignación sin traslape**, reemplazo de conductor en ruta, estados del viaje, soporte por viaje y registro de avisos | F01, F02, F03, F06, F09 | `RESERVA`, `ASIGNACION`, `REASIGNACION`, `HISTORIAL_ESTADO`, `TICKET_SOPORTE` | Alberto |

**Cambio de alcance (diciembre 2026):** la función F08 (gestión de pasajeros) se retiró. La reserva
registra solo la cantidad de pasajeros; la tabla `PASAJERO` se elimina en la migración V3 de reservas.

El **frontend** (Enzo) mantiene las vistas por perfil y reemplaza el almacenamiento local por
llamadas al gateway, servicio por servicio.

### ¿Por qué la asignación está en reservas y no en flota?

La regla crítica de la Propuesta es que **un conductor o un vehículo no puede tener dos viajes
cuyos horarios se traslapen** (incluida la espera). Para comprobarlo hay que mirar todas las
reservas asignadas. Por eso la asignación vive en `reservas-service`, que es dueño de las
reservas, y la verificación se hace **dentro de una sola transacción** de su esquema (respuesta 409
si hay conflicto). `flota-service` solo responde si el conductor y el vehículo **están habilitados**
(documentos aprobados y registro activo).

## 4. Comunicación

- **Frontend → backend:** siempre a través del gateway, por HTTPS y con JSON. Las rutas públicas
  son las mismas de la Propuesta (`/api/auth`, `/api/cotizaciones`, `/api/reservas`, etc.), así
  que el frontend no necesita saber cómo está dividido el backend.
- **Autenticación:** `usuarios-service` emite un JWT firmado con el id, el rol y la expiración.
  El gateway rechaza los tokens inválidos, y cada servicio vuelve a comprobar el rol antes de
  ejecutar la operación.
- **Servicio → servicio:** REST síncrono, solo cuando se necesita un dato de otro dominio, con un
  tiempo máximo de espera de 3 s. Si el otro servicio no responde, la operación se rechaza con un
  mensaje claro y no queda a medias.
- **Sin claves foráneas entre esquemas:** la reserva guarda `conductor_id`, `vehiculo_id` y
  `cliente_id` como referencias, y su validez se confirma por API.
- **Copias deliberadas:** la reserva guarda el precio y la tarifa con que se cotizó, de modo que un
  cambio posterior de tarifas no altera viajes ya solicitados.

### Flujo principal: solicitar y asignar un traslado

```mermaid
sequenceDiagram
  autonumber
  actor C as Cliente
  actor A as Admin
  participant GW as api-gateway
  participant R as reservas-service
  participant CT as catalogo-service
  participant F as flota-service

  C->>GW: POST /api/cotizaciones (origen, destino, modalidad, espera)
  GW->>R: cotizar
  R->>CT: GET /tarifas/vigentes?modalidad=…
  R-->>C: km por ruta + precio con desglose
  C->>GW: POST /api/reservas
  GW->>R: crear reserva (Pendiente, código único, precio congelado)
  R-->>C: código de reserva + correo de confirmación

  A->>GW: POST /api/reservas/{id}/asignacion (conductor, vehículo)
  GW->>R: asignar
  R->>F: ¿conductor y vehículo habilitados?
  alt no habilitado
    F-->>R: documentos sin aprobar o registro inactivo
    R-->>A: 409 · no se puede asignar
  else habilitado
    F-->>R: habilitado
    R->>R: verificar traslape de horario (transacción)
    alt hay traslape
      R-->>A: 409 · conductor o vehículo ocupado en ese horario
    else sin traslape
      R-->>A: asignación guardada · reserva Confirmada
    end
  end
```

## 5. Datos

- **Oracle Autonomous Database** (capa gratuita), con un **esquema por servicio** (`USUARIOS`,
  `CATALOGO`, `FLOTA`, `RESERVAS`) en cada ambiente (desarrollo y pruebas). Cada servicio se
  conecta con su propio usuario y no tiene permisos sobre los demás esquemas.
- El modelo de la semana 4 (`vialunexa_modelo_oracle.sql`) se divide por esquema. Dentro de cada
  servicio se mantienen las tablas, restricciones, claves foráneas e índices. Las relaciones que
  cruzan servicios pasan a ser referencias por id. La regla "solo se asignan conductores
  aprobados" deja de ser un trigger y la aplican `reservas-service` y `flota-service`.
- Los archivos (licencias, permisos y fotos del conductor y del vehículo) se guardan en **Amazon S3**
  (`flota/{uuid}.{ext}`) y además se guarda una copia en Oracle (tabla `ARCHIVO`, BLOB). La lectura
  usa S3 y, si no responde, la copia en Oracle. Así el sistema sigue funcionando cuando vencen las
  credenciales temporales de AWS Academy (riesgo R06). Las fotos se comprimen en el navegador
  (JPEG de 1024 px como máximo) y se sirven solo con sesión iniciada.

## 6. Despliegue

```mermaid
flowchart TB
  subgraph EC2["AWS EC2 · staging (Docker Compose, 4 GB RAM)"]
    NG["nginx<br/>frontend compilado + proxy /api"] --> GW2["api-gateway"]
    GW2 --> S1["usuarios-service"]
    GW2 --> S2["catalogo-service"]
    GW2 --> S3s["flota-service"]
    GW2 --> S4["reservas-service"]
  end
  S1 & S2 & S3s & S4 --> ORA[("Oracle Autonomous DB<br/>Oracle Cloud")]
  S3s --> BUCKET[("Amazon S3")]
```

- **Staging (semana 9, como en la Propuesta):** AWS EC2 con Docker Compose y créditos
  educativos; Azure como entorno alterno. Con seis contenedores se necesitan **~4 GB de RAM**
  (por ejemplo, t3.medium) en lugar de 1–2 GB, y cada JVM se limita a ~256 MB.
- **Servidor de avance (semanas 5 a 8):** Render publica cada servicio por separado, después de
  que pasa el CI de GitHub Actions (`render.yaml`).
- **Desarrollo local:** `docker compose up` levanta todos los servicios en una red interna, donde
  se llaman por nombre (`http://flota-service:8083`).
- Cada servicio tiene su **propio Dockerfile, pruebas y despliegue**; un cambio en un servicio no
  vuelve a publicar los demás.

| Servicio | Puerto local | Carpeta |
|---|---|---|
| Frontend (nginx) | 8080 | `/` |
| catalogo-service | 8081 | `services/catalogo` |
| usuarios-service | 8082 | `services/usuarios` |
| flota-service | 8083 | `services/flota` |
| reservas-service | 8084 | `services/reservas` |
| api-gateway | 8090 | `services/gateway` |

## 7. Patrones

| Patrón | Dónde | Beneficio |
|---|---|---|
| **Microservicios por dominio** | Backend | Cada dominio se desarrolla, prueba y despliega por separado |
| **API Gateway** | `api-gateway` | Una sola entrada, seguridad centralizada y rutas estables para el frontend |
| **Esquema por servicio** | Oracle | Cada servicio es dueño de sus datos; se evita el acoplamiento por base de datos |
| **Capas, Repository, DTO, Service Layer** | Dentro de cada servicio | Se mantienen los de la Propuesta |
| **Adaptador** | Rutas, SMTP y S3 | Cambiar de proveedor sin tocar el negocio (riesgos R05 y R06) |
| **Provider / Context** | React | Estado compartido de sesión, datos y avisos |

## 8. Estado actual

| Componente | Implementado | Desplegado | Observaciones |
|---|---|---|---|
| Frontend | ✅ Sí | ✅ Render | Conectado al gateway (JWT). Búsqueda por código (F03), reemplazo de emergencia (F09), fotos de conductor y vehículo. |
| api-gateway | ✅ Sí (5 pruebas) | ✅ Render | Rutas a los 4 servicios, validación del JWT y CORS. |
| usuarios-service | ✅ Sí (8 pruebas) | ✅ Render | Registro, login con BCrypt, JWT RS256 y clave pública (JWKS). |
| catalogo-service | ✅ Sí (5 pruebas) | ✅ Render | Tarifas con historial (admin) y tipos de servicio; reemplaza a `vialunexa-api`. |
| flota-service | ✅ Sí (12 pruebas) | ✅ Render | Fichas, vehículos, documentos, fotos, revisión, habilitación y desactivación. Archivos en Amazon S3 con copia en Oracle (BLOB); sin credenciales de S3 usa solo Oracle. |
| reservas-service | ✅ Sí (11 pruebas) | ✅ Render | Cotización, reservas, consulta por código (F03), asignación validada con flota y sin traslape, reemplazo de emergencia con historial (F09), estados, soporte. Correos simulados (Render gratuito bloquea SMTP; ver CP-INT-03). |
| Oracle Autonomous Database | ✅ Sí | ✅ Oracle Cloud | Un esquema por servicio, creado con Flyway al desplegar. |

> Los cinco servicios se probaron juntos a través del gateway (flujo completo de reserva,
> documentos, asignación, viaje, soporte y tarifas: 21 verificaciones) y con flota-service apagado
> (la asignación responde 503 en menos de 1 s y la reserva no queda a medias).

## 9. Plan de construcción

| Semana | Entrega |
|---|---|
| 6 | Esquemas en Oracle Cloud · `usuarios-service` (JWT, BCrypt) · `api-gateway` · `catalogo-service` conectado a Oracle |
| 7 | `flota-service` (documentos en S3) · `reservas-service` (cotización, reservas, asignación sin traslape) · el frontend consume la API |
| 8 | Soporte y correos en `reservas-service` · pruebas de integración entre servicios · corrección de defectos |
| 9 | Despliegue en AWS EC2 · prueba de humo · presentación |

## 10. Documentos de la semana 2 que deben actualizarse

| Documento | Sección | Cambio |
|---|---|---|
| Propuesta de Proyecto | Arquitectura (1 a 8) | Reemplazar por este diseño: estilo, componentes, comunicación, despliegue, patrones y la frase que descarta los microservicios |
| Propuesta de Proyecto | Funciones y responsabilidades | Agregar el servicio a cargo de cada integrante (sección 3) |
| Propuesta de Proyecto | Tecnologías · Infraestructura | Agregar Spring Cloud Gateway y el tamaño de EC2 (4 GB) |
| Plan de Pruebas | Estrategia de integración | Pasar de "frontend – API REST – base de datos" a pruebas entre servicios y a través del gateway |
| Plan de Pruebas | Recursos · servidor de staging | Cambiar 1–2 GB de RAM por ~4 GB, y "la API REST en un contenedor" por "un contenedor por servicio" |
| Plan de Gestión de Riesgos | R07 | Cambiar "arquitectura en capas" por microservicios, y agregar un riesgo nuevo: falla o latencia entre servicios (mitigación: tiempo máximo de espera, mensajes claros y pruebas de integración) |
| Plan de Gestión de Calidad | Entregable 9 | Indicar que la integración es por servicio, a través del gateway |
| Plan de Comunicaciones | — | Sin cambios de arquitectura |
