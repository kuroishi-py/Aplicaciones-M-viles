package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.domain.validation.PerfilValidator
import cl.duoc.sabaterreno.domain.validation.RecuperacionValidator
import cl.duoc.sabaterreno.domain.validation.RegistroValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reglas de los formularios de cuenta.
 *
 * Son funciones puras, así que se prueban sin teléfono: es justo lo que
 * permite tener la validación fuera de la interfaz.
 */
class ValidadoresCuentaTest {

    private val rutValido = "15.420.895-K"

    /* ------------------------- Alta de cuenta ------------------------- */

    @Test
    fun `un alta completa y coherente es valida`() {
        val r = RegistroValidator.validar(rutValido, "Camila Rojas", "terreno2026", "terreno2026", "plaza italia")

        assertTrue(r.errores.toString(), r.valido)
    }

    @Test
    fun `el RUT se valida con su digito verificador`() {
        // Mismo cuerpo, dígito cambiado: tiene que caer.
        val r = RegistroValidator.validar("15.420.895-9", "Camila Rojas", "terreno2026", "terreno2026", "saba")

        assertNotNull(r.mensajeDe(Campo.RUT))
    }

    @Test
    fun `las contrasenas tienen que coincidir`() {
        val r = RegistroValidator.validar(rutValido, "Camila Rojas", "terreno2026", "terreno2025", "saba")

        assertFalse(r.valido)
        assertNotNull(r.mensajeDe(Campo.CONFIRMACION))
        // El error es de la confirmación, no de la contraseña en sí.
        assertNull(r.mensajeDe(Campo.CLAVE))
    }

    @Test
    fun `una contrasena corta se rechaza`() {
        val r = RegistroValidator.validar(rutValido, "Camila Rojas", "abc", "abc", "saba")

        assertNotNull(r.mensajeDe(Campo.CLAVE))
    }

    @Test
    fun `un nombre de una letra no sirve`() {
        val r = RegistroValidator.validar(rutValido, "C", "terreno2026", "terreno2026", "saba")

        assertNotNull(r.mensajeDe(Campo.NOMBRE))
    }

    @Test
    fun `sin respuesta de seguridad no se puede crear la cuenta`() {
        // Sin ella no habría forma de recuperar la contraseña después.
        val r = RegistroValidator.validar(rutValido, "Camila Rojas", "terreno2026", "terreno2026", "   ")

        assertNotNull(r.mensajeDe(Campo.RESPUESTA))
    }

    /* ---------------------- Recuperación de clave ---------------------- */

    @Test
    fun `el primer paso solo mira el RUT`() {
        assertTrue(RecuperacionValidator.validarRut(rutValido).valido)
        assertFalse(RecuperacionValidator.validarRut("").valido)
        assertFalse(RecuperacionValidator.validarRut("12345678-9").valido)
    }

    @Test
    fun `el segundo paso exige respuesta y dos veces la clave nueva`() {
        assertTrue(RecuperacionValidator.validarCambio("saba", "nueva2026", "nueva2026").valido)
        assertNotNull(RecuperacionValidator.validarCambio("", "nueva2026", "nueva2026").mensajeDe(Campo.RESPUESTA))
        assertNotNull(RecuperacionValidator.validarCambio("saba", "nueva2026", "otra").mensajeDe(Campo.CONFIRMACION))
    }

    /* ---------------------------- Perfil ------------------------------ */

    @Test
    fun `el nombre del perfil sigue la misma regla que en el alta`() {
        assertTrue(PerfilValidator.validarNombre("Camila Rojas").valido)
        assertFalse(PerfilValidator.validarNombre("  ").valido)
    }

    @Test
    fun `cambiar la clave exige la actual`() {
        val r = PerfilValidator.validarCambioDeClave("", "nueva2026", "nueva2026")

        assertNotNull(r.mensajeDe(Campo.CLAVE_ACTUAL))
    }

    @Test
    fun `la clave nueva no puede ser la misma de antes`() {
        // Si no, el formulario diría «actualizada» sin haber cambiado nada.
        val r = PerfilValidator.validarCambioDeClave("terreno2026", "terreno2026", "terreno2026")

        assertFalse(r.valido)
        assertNotNull(r.mensajeDe(Campo.CLAVE))
    }

    @Test
    fun `un cambio de clave correcto pasa`() {
        assertTrue(PerfilValidator.validarCambioDeClave("terreno2026", "nueva2026", "nueva2026").valido)
    }
}
