# Despliegue continuo de VIALUNEXA

Servidor de avance: cada cambio que se integra a `main` se verifica y se publica solo,
para que el equipo y los docentes vean siempre la última versión.

```
 push a main ──► GitHub Actions (CI) ──► ¿pasa? ──► Render redespliega solo el servicio que cambió
                 · Frontend: lint + build
                 · 5 microservicios: pruebas (mvn verify), en paralelo
                 · Construye las 6 imágenes Docker
```

La arquitectura (servicios, responsabilidades y comunicación) está en [ARQUITECTURA.md](ARQUITECTURA.md).

| Servicio | Carpeta | Puerto local | Salud |
|---|---|---|---|
| `vialunexa-web` – frontend React (nginx) | `/` | 8080 | `/healthz` |
| `vialunexa-gateway` – API Gateway (Spring Cloud Gateway) | `services/gateway` | 8090 | `/actuator/health` |
| `vialunexa-usuarios` – usuarios, login y JWT | `services/usuarios` | 8082 | `/actuator/health` |
| `vialunexa-catalogo` – tarifas y tipos de servicio | `services/catalogo` | 8081 | `/actuator/health` |
| `vialunexa-flota` – conductores, vehículos y documentos | `services/flota` | 8083 | `/actuator/health` |
| `vialunexa-reservas` – cotización, reservas, asignación y soporte | `services/reservas` | 8084 | `/actuator/health` |

Cada servicio tiene su propio Dockerfile, pruebas, esquema de base de datos y despliegue:
un cambio en `services/flota/` solo vuelve a publicar flota.

**¿Qué versión está publicada?** El pie de página de la app muestra el commit del frontend y el
del gateway. Cada servicio responde lo mismo en `/api/version`.

## Puesta en marcha en Render

1. En Render: **Blueprints → tu Blueprint de VIALUNEXA → Sync** (o **New → Blueprint** si es la
   primera vez). Render lee `render.yaml` y crea los seis servicios.
2. Render pide los valores secretos (`sync: false`):
   - **`VITE_GOOGLE_MAPS_KEY`** (web): la clave de Google Maps.
   - **`ADMIN_PASSWORD`** (usuarios): contraseña del administrador. No uses `admin123` en un
     servidor público.
   - **`JWT_PRIVATE_KEY` y `JWT_PUBLIC_KEY`** (usuarios): un par de claves RSA. Sin ellas se
     generan claves temporales y las sesiones se pierden cada vez que el servicio se reinicia.
     Para crearlas (Git Bash):
     ```bash
     openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out privada.pem
     openssl rsa -in privada.pem -pubout -out publica.pem
     ```
     Pega el contenido completo de cada archivo (con las líneas `-----BEGIN …-----`) y luego
     **borra `privada.pem`**. Nunca la subas a GitHub.
   - **`DB_URL`, `DB_USER`, `DB_PASSWORD`** (usuarios, catálogo, flota, reservas): conexión a
     Oracle Autonomous Database. Si los dejas vacíos, el servicio usa una base en memoria
     (sirve para la demo, pero los datos se pierden al reiniciar).
3. **Apply**. El primer despliegue tarda varios minutos (cada servicio compila con Maven).
4. Si Render asignó otras URLs, actualiza en el panel las variables `*_URL`, `JWKS_URL`,
   `CORS_ORIGINS` y `VITE_API_URL` con las URLs reales.
5. El servicio anterior **`vialunexa-api`** ya no se usa (lo reemplaza `vialunexa-catalogo`):
   bórralo desde su página en Render → **Settings → Delete Web Service**.

> **Plan gratuito:** los servicios se "duermen" tras unos 15 minutos sin visitas; la primera
> visita después puede tardar cerca de un minuto por servicio. Las horas gratuitas del plan se
> comparten entre todos los servicios; para la presentación, abre la app unos minutos antes.

## Oracle Autonomous Database (Oracle Cloud)

Cada servicio usa **su propio usuario y esquema** (VX_USUARIOS, VX_CATALOGO, VX_FLOTA, VX_RESERVAS)
y crea sus tablas solo al iniciar, con Flyway (`src/main/resources/db/migration/`). La conexión es
**TLS sin wallet**: no hay archivos que subir a Render, solo tres variables por servicio.

1. **Crear la base:** Oracle Cloud → **Autonomous Database → Create**. Tipo **Transaction
   Processing**, opción **Always Free**, versión 19c o 23ai. Define la contraseña de `ADMIN`.
2. **Red:** en la página de la base → **Network → Access control list → Edit**:
   - agrega las **IP de salida de Render** (en Render: cualquier servicio → **Connect → Outbound**)
     y tu IP actual (botón *Add my IP address*);
   - luego, en **Mutual TLS (mTLS) authentication → Edit**, desmarca *Require mutual TLS*.
     Oracle solo permite desactivar mTLS cuando hay una lista de acceso configurada.
3. **Usuarios:** **Database Actions → SQL**, pega [`db/oracle/01_crear_usuarios.sql`](db/oracle/01_crear_usuarios.sql)
   con tus contraseñas y ejecútalo como script (F5).
4. **Cadena de conexión:** **Database connection → Connection strings**, en *TLS authentication*
   elige **TLS** y copia la del nivel `_low` (o `_tp`). `DB_URL` es esa cadena con el prefijo
   `jdbc:oracle:thin:@`, por ejemplo
   `jdbc:oracle:thin:@(description=(retry_count=20)(retry_delay=3)(address=(protocol=tcps)(port=1521)(host=adb...oraclecloud.com))(connect_data=(service_name=..._low.adb.oraclecloud.com))(security=(ssl_server_dn_match=yes)))`.
5. **Render:** en cada servicio (usuarios, catálogo, flota y reservas) → **Environment**:
   `DB_URL` (la misma en los cuatro), `DB_USER` (`vx_usuarios`, `vx_catalogo`, `vx_flota` o
   `vx_reservas`) y `DB_PASSWORD`. Al guardar, cada servicio se reinicia y crea sus tablas.
6. **Verificar:** ejecuta [`db/oracle/02_verificar.sql`](db/oracle/02_verificar.sql) como ADMIN.

> La capa Always Free admite pocas sesiones simultáneas: cada servicio usa como máximo 3
> conexiones (`DB_POOL_MAX`). Una base Always Free sin uso durante 7 días se detiene; se vuelve a
> iniciar desde la consola (**More actions → Start**).

## Desarrollo local

**Con Docker** (todo, como en producción):

```bash
docker compose --env-file .env.local up --build
# Frontend: http://localhost:8080 · API Gateway: http://localhost:8090
```

**Sin Docker** (requiere JDK 21): en una terminal por servicio,

```bash
cd services/usuarios && ./mvnw spring-boot:run     # en Windows: mvnw.cmd spring-boot:run
cd services/catalogo && ./mvnw spring-boot:run
cd services/flota    && ./mvnw spring-boot:run
cd services/reservas && ./mvnw spring-boot:run
cd services/gateway  && ./mvnw spring-boot:run
npm run dev                                         # frontend
```

Cuentas de prueba (creadas al iniciar usuarios-service): `admin@vialunexa.cl / admin123`,
`conductor@vialunexa.cl / conductor123`, `cliente@vialunexa.cl / cliente123`.

## API (a través del gateway)

| Ruta | Servicio | Acceso |
|---|---|---|
| `POST /api/auth/registro`, `POST /api/auth/login` | usuarios | Público |
| `GET/PATCH /api/usuarios/me` | usuarios | Con sesión |
| `GET /api/tarifas`, `GET /api/tarifas/vigente`, `GET /api/servicios` | catálogo | Público |
| `POST /api/tarifas`, `GET /api/tarifas/historial` | catálogo | Administrador |
| `GET/PUT /api/conductores/me`, `PUT /api/vehiculos/me`, `POST /api/documentos` | flota | Conductor |
| `GET /api/conductores`, `GET /api/vehiculos`, `GET /api/documentos/pendientes`, `PATCH /api/documentos/{id}/revision` | flota | Administrador |
| `GET /api/conductores/{id}/habilitacion`, `GET /api/documentos/{id}/archivo` | flota | Admin o el conductor dueño |
| `POST /api/cotizaciones` | reservas | Público |
| `POST/GET /api/reservas`, `GET /api/reservas/{id}`, `PATCH /api/reservas/{id}/estado` | reservas | Cliente (las propias) y administrador |
| `POST/DELETE /api/reservas/{id}/asignacion` | reservas | Administrador |
| `GET /api/servicios-asignados`, `PATCH /api/servicios-asignados/{id}/estado` | reservas | Conductor |
| `POST/GET /api/soporte`, `PATCH /api/soporte/{id}` | reservas | Cliente/conductor (sus viajes) · admin responde |

## Variables de entorno

| Variable | Servicio | Uso |
|---|---|---|
| `VITE_API_URL` | web (al compilar) | URL pública del API Gateway |
| `VITE_GOOGLE_MAPS_KEY` | web (al compilar) | Clave de Google Maps (opcional) |
| `USUARIOS_URL`, `CATALOGO_URL`, `FLOTA_URL`, `RESERVAS_URL` | gateway, reservas (catálogo y flota) y flota (reservas, para no eliminar conductores con viajes activos) | Dónde está cada servicio |
| `JWKS_URL` | gateway, catálogo, flota, reservas | Clave pública de usuarios para validar los JWT |
| `CORS_ORIGINS` | gateway | Dominios del frontend autorizados |
| `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` | usuarios | Claves RSA (PEM) para firmar los JWT |
| `ADMIN_PASSWORD`, `DEMO_DATA` | usuarios | Contraseña del admin; crear o no las cuentas de prueba |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | usuarios, catálogo, flota, reservas | Oracle Autonomous Database |
| `ARCHIVOS_DIR` | flota | Solo para leer documentos antiguos guardados en disco; los nuevos van a la tabla `archivo` de la base de datos |
| `PORT` | todos | Puerto (Render lo asigna) |
