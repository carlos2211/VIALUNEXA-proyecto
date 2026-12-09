-- =====================================================================
-- VIALUNEXA · Usuarios de Oracle Autonomous Database (uno por microservicio)
--
-- Ejecutar UNA vez como ADMIN en Oracle Cloud:
--   Autonomous Database → Database Actions → SQL → pegar → "Ejecutar script" (F5)
--
-- Antes de ejecutar, reemplaza las cuatro contraseñas <...> (12 a 30 caracteres,
-- con mayúscula, minúscula y número; sin comillas dobles). Guárdalas: se configuran
-- en Render como DB_PASSWORD de cada servicio. No las subas a GitHub.
--
-- Cada servicio crea sus propias tablas al iniciar (Flyway), dentro de su esquema.
-- Ningún usuario tiene permisos sobre los esquemas de los demás.
-- =====================================================================

CREATE USER vx_usuarios IDENTIFIED BY "<CLAVE_USUARIOS>" QUOTA 200M ON DATA;
CREATE USER vx_catalogo IDENTIFIED BY "<CLAVE_CATALOGO>" QUOTA 50M  ON DATA;
CREATE USER vx_flota    IDENTIFIED BY "<CLAVE_FLOTA>"    QUOTA 200M ON DATA;
CREATE USER vx_reservas IDENTIFIED BY "<CLAVE_RESERVAS>" QUOTA 500M ON DATA;

-- Solo lo necesario para conectarse y crear sus propias tablas, índices y secuencias
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW TO vx_usuarios;
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW TO vx_catalogo;
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW TO vx_flota;
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW TO vx_reservas;

-- Verificación: deben aparecer los cuatro usuarios
SELECT username, account_status, default_tablespace
FROM dba_users
WHERE username LIKE 'VX\_%' ESCAPE '\'
ORDER BY username;
