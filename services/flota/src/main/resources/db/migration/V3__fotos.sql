-- Foto del conductor y del vehículo (CP-CON-02). La referencia apunta a S3 y a su copia en ARCHIVO.
ALTER TABLE conductor ADD foto_ref VARCHAR2(500);
ALTER TABLE vehiculo  ADD foto_ref VARCHAR2(500);
