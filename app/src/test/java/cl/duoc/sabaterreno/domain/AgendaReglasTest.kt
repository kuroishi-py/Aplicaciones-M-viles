package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.domain.model.CodecChecklist
import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import cl.duoc.sabaterreno.domain.model.ItemChecklist
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AgendaReglasTest {

    private val zona = ZoneId.of("America/Santiago")

    // Lunes 16 de noviembre de 2026, 10:30 en Santiago.
    private val lunes = LocalDate.of(2026, 11, 16)

    private fun entrada(
        repeticion: Repeticion = Repeticion.NUNCA,
        titulo: String = "Limpieza LPR",
        hora: Int = 10
    ) = EntradaAgenda(
        parkingId = "plaza-italia",
        tipo = TipoAgenda.MANTENCION,
        titulo = titulo,
        inicio = lunes.atTime(hora, 30).atZone(zona).toInstant().toEpochMilli(),
        repeticion = repeticion
    )

    @Test
    fun `una entrada unica ocurre solo el dia que se programo`() {
        val e = entrada()

        assertTrue(AgendaReglas.ocurreEn(e, lunes, zona))
        assertFalse(AgendaReglas.ocurreEn(e, lunes.plusDays(1), zona))
        assertFalse(AgendaReglas.ocurreEn(e, lunes.minusDays(1), zona))
    }

    @Test
    fun `la semanal cae el mismo dia de la semana y nunca antes de empezar`() {
        val e = entrada(Repeticion.SEMANAL)

        assertTrue(AgendaReglas.ocurreEn(e, lunes.plusWeeks(2), zona))
        assertFalse(AgendaReglas.ocurreEn(e, lunes.plusDays(3), zona))
        assertFalse(AgendaReglas.ocurreEn(e, lunes.minusWeeks(1), zona))
    }

    @Test
    fun `la diaria cae todos los dias desde el inicio`() {
        val e = entrada(Repeticion.DIARIO)

        assertTrue((1L..10L).all { AgendaReglas.ocurreEn(e, lunes.plusDays(it), zona) })
    }

    @Test
    fun `la mensual cae el mismo numero de dia`() {
        val e = entrada(Repeticion.MENSUAL)

        assertTrue(AgendaReglas.ocurreEn(e, LocalDate.of(2026, 12, 16), zona))
        assertFalse(AgendaReglas.ocurreEn(e, LocalDate.of(2026, 12, 17), zona))
    }

    @Test
    fun `lo del dia sale ordenado por hora`() {
        val tarde = entrada(titulo = "Tarde", hora = 15)
        val manana = entrada(titulo = "Mañana", hora = 9)

        val dia = AgendaReglas.delDia(listOf(tarde, manana), lunes, zona)

        assertEquals(listOf("Mañana", "Tarde"), dia.map { it.entrada.titulo })
    }

    @Test
    fun `una repeticion conserva la hora local aunque cambie el dia`() {
        val e = entrada(Repeticion.SEMANAL, hora = 10)

        val siguiente = AgendaReglas.delDia(listOf(e), lunes.plusWeeks(1), zona).single()

        assertEquals(
            lunes.plusWeeks(1).atTime(10, 30).atZone(zona).toInstant().toEpochMilli(),
            siguiente.inicio
        )
    }

    @Test
    fun `una repeticion no se da por completada`() {
        val e = entrada(Repeticion.SEMANAL).copy(completada = true)

        assertFalse(AgendaReglas.delDia(listOf(e), lunes.plusWeeks(1), zona).single().completada)
    }

    @Test
    fun `la semana cuenta cuantas cosas hay cada dia`() {
        val cantidades = AgendaReglas.cantidadPorDia(
            listOf(entrada(), entrada(Repeticion.DIARIO, "Ronda")),
            lunes,
            zona
        )

        assertEquals(7, cantidades.size)
        assertEquals(2, cantidades[lunes])
        assertEquals(1, cantidades[lunes.plusDays(1)])
    }

    @Test
    fun `los proximos no incluyen hoy`() {
        val proximos = AgendaReglas.proximos(listOf(entrada(Repeticion.DIARIO)), lunes, 3, zona)

        assertEquals(listOf(1L, 2L, 3L).map { lunes.plusDays(it) }, proximos.map { it.dia })
    }

    @Test
    fun `el lunes de cualquier dia de la semana`() {
        assertEquals(lunes, AgendaReglas.lunesDe(lunes))
        assertEquals(lunes, AgendaReglas.lunesDe(LocalDate.of(2026, 11, 22))) // domingo
    }

    /* ----------------------- Preparación previa ----------------------- */

    @Test
    fun `la preparacion se guarda y se lee sin perder lo tildado`() {
        val items = listOf(
            ItemChecklist("Revisar barreras de salida", true),
            ItemChecklist("Reponer rollo de boletas", false)
        )

        assertEquals(items, CodecChecklist.decodificar(CodecChecklist.codificar(items)))
    }

    @Test
    fun `un texto vacio es una preparacion vacia`() {
        assertTrue(CodecChecklist.decodificar("").isEmpty())
        assertEquals("", CodecChecklist.codificar(emptyList()))
    }

    @Test
    fun `una linea danada se ignora en vez de romper la lectura`() {
        val leido = CodecChecklist.decodificar("1|Bien\nbasura sin separador\n0|Otra")

        assertEquals(listOf("Bien", "Otra"), leido.map { it.texto })
    }

    @Test
    fun `el evento esta preparado solo cuando todo esta tildado`() {
        val pendiente = entrada().copy(checklist = listOf(ItemChecklist("a", true), ItemChecklist("b")))
        val listo = pendiente.copy(checklist = pendiente.checklist.map { it.copy(hecho = true) })

        assertFalse(pendiente.preparado)
        assertEquals(1, pendiente.hechos)
        assertTrue(listo.preparado)
        assertFalse(entrada().preparado) // sin preparación no hay nada que marcar
    }
}
