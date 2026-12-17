package cl.vialunexa.flota;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.vialunexa.flota.archivos.ArchivoStorage;
import cl.vialunexa.flota.archivos.ObjetosS3;

/** S3 como almacenamiento principal y la base de datos como respaldo (credenciales de AWS Academy que vencen) */
class ArchivoNubeTests {

    static final byte[] FOTO = { 1, 2, 3 };
    ArchivoStorage.BaseDatos base;
    ObjetosS3 s3;
    ArchivoStorage.Nube nube;

    @BeforeEach
    void setUp() {
        base = mock(ArchivoStorage.BaseDatos.class);
        s3 = mock(ObjetosS3.class);
        nube = new ArchivoStorage.Nube(base, s3);
        when(base.guardar(any(), anyString())).thenReturn("db:7");
        when(base.leer("db:7")).thenReturn(FOTO);
    }

    @Test
    void sinS3SeGuardaSoloEnLaBase() {
        when(s3.activo()).thenReturn(false);
        assertEquals("db:7", nube.guardar(FOTO, "jpg"));
        verify(s3, never()).subir(anyString(), any());
        assertArrayEquals(FOTO, nube.leer("db:7"));
    }

    @Test
    void conS3SeSubeYSeLeeDesdeS3() {
        when(s3.activo()).thenReturn(true);
        String ref = nube.guardar(FOTO, "jpg");
        assertTrue(ref.matches("s3:flota/[0-9a-f]{12}\\.jpg\\|db:7"), ref);
        String clave = ref.substring(3, ref.indexOf('|'));
        verify(s3).subir(clave, FOTO);

        when(s3.bajar(clave)).thenReturn(new byte[] { 9 });
        assertArrayEquals(new byte[] { 9 }, nube.leer(ref));

        nube.eliminar(ref);
        verify(s3).borrar(clave);
        verify(base).eliminar("db:7");
    }

    @Test
    void cadaConductorTieneSuCarpetaEnS3() {
        when(s3.activo()).thenReturn(true);
        String ref = nube.guardar(FOTO, "jpg", "Pedro Soto Díaz 12", "foto-vehiculo-PKRT52");
        assertTrue(ref.matches("s3:flota/pedro-soto-diaz-12/foto-vehiculo-pkrt52-[0-9a-f]{12}\\.jpg\\|db:7"), ref);

        // un nombre con "../" o símbolos no puede salirse de la carpeta flota/
        ref = nube.guardar(FOTO, "png", "../../Ñandú / O'Higgins 3", "licencia");
        assertTrue(ref.matches("s3:flota/nandu-o-higgins-3/licencia-[0-9a-f]{12}\\.png\\|db:7"), ref);
    }

    @Test
    void siS3FallaSeUsaLaCopiaDeLaBase() {
        when(s3.activo()).thenReturn(true);
        // credenciales vencidas al subir: queda solo la copia
        doThrow(new RuntimeException("ExpiredToken")).when(s3).subir(anyString(), any());
        assertEquals("db:7", nube.guardar(FOTO, "jpg"));

        // credenciales vencidas al leer un archivo que sí está en S3: se usa la copia
        when(s3.bajar("flota/x.jpg")).thenThrow(new RuntimeException("ExpiredToken"));
        assertArrayEquals(FOTO, nube.leer("s3:flota/x.jpg|db:7"));

        // S3 desactivado (laboratorio cerrado): también se lee la copia
        when(s3.activo()).thenReturn(false);
        assertArrayEquals(FOTO, nube.leer("s3:flota/x.jpg|db:7"));
    }
}
