package cl.duoc.sabaterreno.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Desde qué versión de Android hace falta pedir permiso para hablar con la
 * red local.
 *
 * Es la única parte del permiso que se puede comprobar sin un teléfono: el
 * resto —si está concedido— lo responde el sistema.
 */
class PermisoRedLocalTest {

    @Test
    fun `Android 16 y posteriores lo exigen`() {
        assertTrue("Android 16", PermisoRedLocal.loExige(36))
        assertTrue("Android 17", PermisoRedLocal.loExige(37))
        assertTrue("una versión futura", PermisoRedLocal.loExige(45))
    }

    @Test
    fun `antes de Android 16 no existe y no se pide`() {
        assertFalse("Android 15", PermisoRedLocal.loExige(35))
        assertFalse("Android 14", PermisoRedLocal.loExige(34))
        // El mínimo que admite la aplicación.
        assertFalse("Android 8", PermisoRedLocal.loExige(26))
    }

    @Test
    fun `el nombre del permiso es el del sistema`() {
        // Se escribe a mano; si se equivoca una letra, el sistema no lo
        // reconoce y no lo concede nunca, sin decir por qué.
        assertEquals("android.permission.ACCESS_LOCAL_NETWORK", PermisoRedLocal.NOMBRE)
    }
}
