-- Nombre y teléfono de quien reporta (vienen del JWT emitido por usuarios-service),
-- para que el administrador pueda contactarlo sin consultar otro servicio.
ALTER TABLE ticket_soporte ADD autor_nombre VARCHAR2(60);
ALTER TABLE ticket_soporte ADD autor_telefono VARCHAR2(20);
