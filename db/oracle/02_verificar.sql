-- =====================================================================
-- VIALUNEXA · Verificación después de conectar los servicios
-- Ejecutar como ADMIN en Database Actions → SQL, una vez que los cuatro
-- servicios arrancaron conectados a Oracle (Flyway crea las tablas al iniciar).
-- =====================================================================

-- Tablas creadas por cada microservicio en su propio esquema
SELECT owner AS esquema, COUNT(*) AS tablas, LISTAGG(table_name, ', ') WITHIN GROUP (ORDER BY table_name) AS detalle
FROM all_tables
WHERE owner IN ('VX_USUARIOS', 'VX_CATALOGO', 'VX_FLOTA', 'VX_RESERVAS')
GROUP BY owner
ORDER BY owner;

-- Migraciones aplicadas por Flyway en cada esquema (success = 1)
SELECT 'VX_USUARIOS' AS esquema, version, description, success FROM vx_usuarios."flyway_schema_history"
UNION ALL SELECT 'VX_CATALOGO', version, description, success FROM vx_catalogo."flyway_schema_history"
UNION ALL SELECT 'VX_FLOTA',    version, description, success FROM vx_flota."flyway_schema_history"
UNION ALL SELECT 'VX_RESERVAS', version, description, success FROM vx_reservas."flyway_schema_history";

-- Sesiones abiertas por los servicios (la capa Always Free admite pocas a la vez)
SELECT username, COUNT(*) AS sesiones
FROM v$session
WHERE username LIKE 'VX\_%' ESCAPE '\'
GROUP BY username;
