package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.domain.rules.Clima
import cl.duoc.sabaterreno.domain.rules.CondicionClima
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El dato del clima lo entrega una API externa, pero **qué significa para la
 * operación** es una regla nuestra: cuándo conviene revisar primero los
 * equipos que están a la intemperie. Eso vive en el dominio y se prueba sin
 * red.
 */
class ClimaTest {

    private fun clima(
        temperatura: Double? = 18.0,
        precipitacion: Double? = 0.0,
        viento: Double? = 10.0,
        condicion: CondicionClima = CondicionClima.DESPEJADO
    ) = Clima(temperatura, precipitacion, viento, condicion, "2026-11-28T14:30")

    /* ------------------------- Códigos WMO -------------------------------- */

    @Test
    fun `los codigos de cielo despejado se reconocen`() {
        assertEquals(CondicionClima.DESPEJADO, CondicionClima.deCodigoWmo(0))
        assertEquals(CondicionClima.DESPEJADO, CondicionClima.deCodigoWmo(1))
    }

    @Test
    fun `los codigos de nubosidad se reconocen`() {
        assertEquals(CondicionClima.NUBLADO, CondicionClima.deCodigoWmo(2))
        assertEquals(CondicionClima.NUBLADO, CondicionClima.deCodigoWmo(3))
    }

    @Test
    fun `la niebla se considera condicion severa porque afecta al LPR`() {
        assertEquals(CondicionClima.NIEBLA, CondicionClima.deCodigoWmo(45))
        assertTrue(CondicionClima.NIEBLA.severa)
    }

    @Test
    fun `la llovizna no es severa pero la lluvia si`() {
        assertEquals(CondicionClima.LLOVIZNA, CondicionClima.deCodigoWmo(51))
        assertFalse(CondicionClima.LLOVIZNA.severa)

        assertEquals(CondicionClima.LLUVIA, CondicionClima.deCodigoWmo(63))
        assertTrue(CondicionClima.LLUVIA.severa)
    }

    @Test
    fun `nieve, chubascos y tormenta son severos`() {
        assertTrue(CondicionClima.deCodigoWmo(75).severa)
        assertTrue(CondicionClima.deCodigoWmo(81).severa)
        assertTrue(CondicionClima.deCodigoWmo(95).severa)
    }

    @Test
    fun `un codigo fuera de la tabla no se inventa`() {
        assertEquals(CondicionClima.DESCONOCIDO, CondicionClima.deCodigoWmo(999))
        assertEquals(CondicionClima.DESCONOCIDO, CondicionClima.deCodigoWmo(null))
    }

    /* ------------------- Impacto en los equipos exteriores ---------------- */

    @Test
    fun `un dia despejado y sin viento no afecta a los equipos exteriores`() {
        val resultado = clima()

        assertFalse(resultado.afectaEquiposExteriores)
        assertNull(resultado.advertencia)
    }

    @Test
    fun `una condicion severa afecta a los equipos exteriores`() {
        val resultado = clima(condicion = CondicionClima.TORMENTA)

        assertTrue(resultado.afectaEquiposExteriores)
        assertNotNull(resultado.advertencia)
        assertTrue(resultado.advertencia!!.contains("barreras"))
    }

    @Test
    fun `la lluvia leve ya afecta porque ensucia los lentes del LPR`() {
        val resultado = clima(precipitacion = 0.5, condicion = CondicionClima.LLOVIZNA)

        assertTrue(resultado.afectaEquiposExteriores)
        assertTrue(resultado.advertencia!!.contains("LPR"))
    }

    @Test
    fun `una traza de lluvia por debajo del umbral no dispara la advertencia`() {
        val resultado = clima(precipitacion = 0.1, condicion = CondicionClima.LLOVIZNA)

        assertFalse(resultado.afectaEquiposExteriores)
        assertNull(resultado.advertencia)
    }

    @Test
    fun `el viento fuerte afecta aunque no llueva`() {
        val resultado = clima(viento = 45.0, condicion = CondicionClima.NUBLADO)

        assertTrue(resultado.afectaEquiposExteriores)
        assertTrue(resultado.advertencia!!.contains("Viento"))
    }

    @Test
    fun `el viento justo en el umbral ya cuenta`() {
        assertTrue(clima(viento = 40.0, condicion = CondicionClima.NUBLADO).afectaEquiposExteriores)
        assertFalse(clima(viento = 39.9, condicion = CondicionClima.NUBLADO).afectaEquiposExteriores)
    }

    @Test
    fun `sin datos de lluvia ni viento no se asume lo peor`() {
        val resultado = clima(precipitacion = null, viento = null)

        assertFalse(resultado.afectaEquiposExteriores)
    }

    /* ------------------------------ Resumen ------------------------------- */

    @Test
    fun `el resumen muestra la condicion y la temperatura redondeada`() {
        val resultado = clima(temperatura = 17.6, condicion = CondicionClima.NUBLADO)

        assertEquals("Nublado · 18 °C", resultado.resumen)
    }

    @Test
    fun `el resumen omite la temperatura si el servicio no la entrego`() {
        val resultado = clima(temperatura = null, condicion = CondicionClima.NUBLADO)

        assertEquals("Nublado", resultado.resumen)
    }

    @Test
    fun `el resumen solo menciona el viento cuando vale la pena`() {
        val suave = clima(temperatura = 18.0, viento = 10.0, condicion = CondicionClima.DESPEJADO)
        val fuerte = clima(temperatura = 18.0, viento = 32.0, condicion = CondicionClima.DESPEJADO)

        assertFalse(suave.resumen.contains("viento"))
        assertTrue(fuerte.resumen.contains("viento 32 km/h"))
    }

    @Test
    fun `una condicion severa manda sobre la advertencia de lluvia`() {
        val resultado = clima(precipitacion = 5.0, condicion = CondicionClima.TORMENTA)

        assertTrue(resultado.advertencia!!.contains("Condiciones adversas"))
    }
}
