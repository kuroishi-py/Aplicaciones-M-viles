package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.rules.Sla
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plazos de atención: 2 h para fuera de servicio, 4 h para degradado. */
class SlaTest {

    private val hora = 3_600_000L
    private val minuto = 60_000L

    private fun ticket(
        severidad: Severidad,
        creado: Long = 0L,
        cerrado: Long? = null
    ) = Ticket(
        id = "SAU-2026-0001",
        parkingId = "plaza-italia",
        equipoId = "barrera-out",
        falla = "Brazo no sube",
        severidad = severidad,
        estado = if (cerrado == null) EstadoTicket.ESCALADO else EstadoTicket.CERRADO,
        autor = "Camila Rojas",
        observacion = "",
        creado = creado,
        cerrado = cerrado
    )

    @Test
    fun `cada gravedad tiene su plazo`() {
        assertEquals(2, Sla.limiteHoras(Severidad.FUERA_DE_SERVICIO))
        assertEquals(4, Sla.limiteHoras(Severidad.DEGRADADO))
        assertNull(Sla.limiteHoras(Severidad.OPERATIVO))
    }

    @Test
    fun `a la mitad del plazo se ha gastado la mitad`() {
        val t = ticket(Severidad.FUERA_DE_SERVICIO)

        assertEquals(0.5f, Sla.consumido(t, ahora = 1 * hora), 0.001f)
    }

    @Test
    fun `entre el 75 por ciento y el plazo esta por vencer`() {
        val t = ticket(Severidad.FUERA_DE_SERVICIO)

        assertFalse(Sla.porVencer(t, ahora = 80 * minuto))
        assertTrue(Sla.porVencer(t, ahora = 100 * minuto))
        assertFalse(Sla.vencido(t, ahora = 100 * minuto))
    }

    @Test
    fun `pasado el plazo queda vencida`() {
        val t = ticket(Severidad.DEGRADADO)

        assertTrue(Sla.vencido(t, ahora = 4 * hora))
        assertFalse(Sla.porVencer(t, ahora = 5 * hora))
    }

    @Test
    fun `una incidencia cerrada no se marca vencida aunque haya pasado el tiempo`() {
        val t = ticket(Severidad.FUERA_DE_SERVICIO, cerrado = 1 * hora)

        assertFalse(Sla.vencido(t, ahora = 100 * hora))
        assertEquals(true, Sla.cumplido(t))
    }

    @Test
    fun `cerrar despues del plazo es un incumplimiento`() {
        val t = ticket(Severidad.FUERA_DE_SERVICIO, cerrado = 3 * hora)

        assertEquals(false, Sla.cumplido(t))
    }

    @Test
    fun `si sigue abierta aun no se sabe si cumplio`() {
        assertNull(Sla.cumplido(ticket(Severidad.DEGRADADO)))
    }

    @Test
    fun `el texto dice cuanto queda o cuanto se pasó`() {
        val t = ticket(Severidad.FUERA_DE_SERVICIO)

        assertEquals("Vence en 1 h 05 min", Sla.textoRestante(t, ahora = 55 * minuto))
        assertEquals("Vencido hace 20 min", Sla.textoRestante(t, ahora = 140 * minuto))
    }

    @Test
    fun `la duracion se escribe en horas y minutos`() {
        assertEquals("25 min", Sla.duracion(25 * minuto))
        assertEquals("1 h 52 min", Sla.duracion(112 * minuto))
        assertEquals("0 min", Sla.duracion(-5))
    }
}
