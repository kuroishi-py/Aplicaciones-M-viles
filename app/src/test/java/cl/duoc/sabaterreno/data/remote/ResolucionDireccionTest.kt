package cl.duoc.sabaterreno.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La regla de precedencia con que la app decide a qué servidor apuntar.
 *
 * Es la parte del descubrimiento automático que se puede probar sin red y sin
 * Android: el resto —escuchar mDNS, hablar con el sistema— depende del
 * teléfono y se valida ejecutando la app.
 */
class ResolucionDireccionTest {

    private val porDefecto = "10.0.2.2"

    /* --------------------- Precedencia --------------------- */

    @Test
    fun `sin nada configurado se usa la direccion compilada`() {
        val elegida = ResolucionDireccion.elegir(null, null, porDefecto)

        assertEquals(porDefecto, elegida.host)
        assertEquals(OrigenDireccion.POR_DEFECTO, elegida.origen)
    }

    @Test
    fun `lo encontrado en la red gana a la direccion compilada`() {
        val elegida = ResolucionDireccion.elegir(null, "192.168.1.25", porDefecto)

        assertEquals("192.168.1.25", elegida.host)
        assertEquals(OrigenDireccion.DESCUBIERTA, elegida.origen)
    }

    @Test
    fun `lo escrito a mano gana al descubrimiento`() {
        // Si alguien se tomó el trabajo de escribir una dirección es porque el
        // automático no le servía: que se la pise sería desesperante.
        val elegida = ResolucionDireccion.elegir("10.0.0.7", "192.168.1.25", porDefecto)

        assertEquals("10.0.0.7", elegida.host)
        assertEquals(OrigenDireccion.MANUAL, elegida.origen)
    }

    @Test
    fun `lo escrito a mano gana aunque no se haya descubierto nada`() {
        val elegida = ResolucionDireccion.elegir("10.0.0.7", null, porDefecto)

        assertEquals(OrigenDireccion.MANUAL, elegida.origen)
    }

    /* ----------------- Entradas degeneradas ---------------- */

    @Test
    fun `una direccion guardada en blanco se ignora`() {
        val elegida = ResolucionDireccion.elegir("   ", "192.168.1.25", porDefecto)

        assertEquals("192.168.1.25", elegida.host)
        assertEquals(OrigenDireccion.DESCUBIERTA, elegida.origen)
    }

    @Test
    fun `una direccion vacia se ignora`() {
        assertEquals(porDefecto, ResolucionDireccion.elegir("", "", porDefecto).host)
    }

    @Test
    fun `se recortan los espacios alrededor`() {
        val elegida = ResolucionDireccion.elegir("  10.0.0.7  ", null, porDefecto)

        assertEquals("10.0.0.7", elegida.host)
    }

    /* ---------------- Forma de la dirección ---------------- */

    @Test
    fun `una IP y un nombre de host son validos`() {
        assertTrue(DireccionServidor.pareceValida("192.168.1.25"))
        assertTrue(DireccionServidor.pareceValida("10.0.2.2"))
        assertTrue(DireccionServidor.pareceValida("localhost"))
        assertTrue(DireccionServidor.pareceValida("saba-incidencias.local"))
    }

    @Test
    fun `se rechaza lo que no es un host`() {
        // Son los errores que de verdad comete la gente al escribirlo.
        assertFalse(DireccionServidor.pareceValida(""))
        assertFalse(DireccionServidor.pareceValida("   "))
        assertFalse(DireccionServidor.pareceValida("http://192.168.1.25"))
        assertFalse(DireccionServidor.pareceValida("192.168.1.25:8001"))
        assertFalse(DireccionServidor.pareceValida("192.168.1.25/api"))
        assertFalse(DireccionServidor.pareceValida("192.168 1.25"))
    }

    @Test
    fun `se rechaza una direccion absurdamente larga`() {
        assertFalse(DireccionServidor.pareceValida("a".repeat(300)))
    }

    /* ------------------ Aplicar al cliente ----------------- */

    @Test
    fun `aplicar deja el cliente apuntando a lo elegido`() {
        try {
            ResolucionDireccion.aplicar("192.168.1.99", null, porDefecto)

            assertEquals("192.168.1.99", DireccionServidor.host)
            assertEquals(OrigenDireccion.MANUAL, DireccionServidor.origen)
        } finally {
            DireccionServidor.volverAlPorDefecto()
        }
    }

    @Test
    fun `volver al por defecto restaura la direccion compilada`() {
        ResolucionDireccion.aplicar("192.168.1.99", null, porDefecto)

        DireccionServidor.volverAlPorDefecto()

        assertEquals(DireccionServidor.porDefecto, DireccionServidor.host)
        assertEquals(OrigenDireccion.POR_DEFECTO, DireccionServidor.origen)
    }
}
