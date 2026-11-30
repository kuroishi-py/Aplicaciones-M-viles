package cl.duoc.sabaterreno.data.repo

import cl.duoc.sabaterreno.data.local.AgendaDao
import cl.duoc.sabaterreno.data.local.AgendaEntity
import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.remote.AgendaActualizarDto
import cl.duoc.sabaterreno.data.remote.AgendaCrearDto
import cl.duoc.sabaterreno.data.remote.AgendaDto
import cl.duoc.sabaterreno.data.remote.ApiClima
import cl.duoc.sabaterreno.data.remote.ApiIncidencias
import cl.duoc.sabaterreno.data.remote.ApiOperaciones
import cl.duoc.sabaterreno.data.remote.AsignacionDto
import cl.duoc.sabaterreno.data.remote.EscalamientoDto
import cl.duoc.sabaterreno.data.remote.IntervencionDto
import cl.duoc.sabaterreno.data.remote.ItemChecklistDto
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.domain.model.ItemChecklist
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * Agenda, asignación y escalamiento en el repositorio. Mismas reglas que el
 * resto: lo que se escribe va primero al servicio y la caché sólo cambia si
 * éste lo aceptó.
 */
class RepositorioAgendaTest {

    private lateinit var db: SabaDatabase
    private lateinit var dao: AgendaDao
    private lateinit var apiOperaciones: ApiOperaciones
    private lateinit var apiIncidencias: ApiIncidencias
    private lateinit var repo: SabaRepository

    private fun dto(id: Long = 5, checklist: List<ItemChecklistDto> = emptyList()) = AgendaDto(
        id = id, parkingId = "plaza-italia", tipo = "EVENTO", titulo = "Partido",
        detalle = "d", inicio = "2026-11-30T13:30:00Z", duracionMin = 240,
        responsable = "Operador de turno", repeticion = "SEMANAL", impacto = "Alta afluencia",
        completada = false, checklist = checklist
    )

    @Before
    fun preparar() {
        dao = mockk(relaxed = true)
        db = mockk { every { agenda() } returns dao }
        apiOperaciones = mockk()
        apiIncidencias = mockk()
        repo = SabaRepository(db, apiIncidencias, apiOperaciones, mockk<ApiClima>())
    }

    private suspend fun programarEjemplo() = repo.programar(
        parkingId = "plaza-italia", tipo = TipoAgenda.EVENTO, titulo = "  Partido ",
        detalle = "d", inicio = 1_795_876_200_000L, duracionMin = 240, responsable = "Operador de turno",
        repeticion = Repeticion.SEMANAL, impacto = "Alta afluencia",
        preparacion = listOf(" Revisar barreras ", "Reponer boletas"), autor = "Marcela"
    )

    @Test
    fun `programar envia los datos limpios y guarda la respuesta en la cache`() = runTest {
        val cuerpo = slot<AgendaCrearDto>()
        coEvery { apiOperaciones.crearAgenda(capture(cuerpo)) } returns dto()

        val r = programarEjemplo()

        assertEquals(Resultado.Exito(5L), r)
        assertEquals("Partido", cuerpo.captured.titulo)
        assertEquals("EVENTO", cuerpo.captured.tipo)
        assertEquals("SEMANAL", cuerpo.captured.repeticion)
        assertEquals(listOf("Revisar barreras", "Reponer boletas"), cuerpo.captured.checklist.map { it.texto })
        assertTrue(cuerpo.captured.inicio.endsWith("Z"))
        coVerify { dao.insertar(match { it.id == 5L && it.parkingId == "plaza-italia" }) }
    }

    @Test
    fun `si el servicio no responde programar no toca la cache`() = runTest {
        coEvery { apiOperaciones.crearAgenda(any()) } throws IOException("sin red")

        val r = programarEjemplo()

        assertTrue(r is Resultado.Fallo)
        coVerify(exactly = 0) { dao.insertar(any()) }
    }

    @Test
    fun `sincronizar reemplaza la cache con lo que respondio el servicio`() = runTest {
        coEvery { apiOperaciones.agenda() } returns listOf(dto(1), dto(2))
        val guardadas = slot<List<AgendaEntity>>()

        val r = repo.sincronizarAgenda()

        assertEquals(Resultado.Exito(2), r)
        coVerify { dao.reemplazarTodas(capture(guardadas)) }
        assertEquals(listOf(1L, 2L), guardadas.captured.map { it.id })
    }

    @Test
    fun `si sincronizar falla se conserva la copia local`() = runTest {
        coEvery { apiOperaciones.agenda() } throws IOException("sin red")

        val r = repo.sincronizarAgenda()

        assertTrue(r is Resultado.Fallo)
        coVerify(exactly = 0) { dao.reemplazarTodas(any()) }
    }

    @Test
    fun `completar marca hecha la entrada y guarda lo que devolvio el servicio`() = runTest {
        coEvery { apiOperaciones.actualizarAgenda(5, AgendaActualizarDto(completada = true)) } returns
            dto().copy(completada = true)

        val r = repo.completarAgenda(5, true)

        assertEquals(Resultado.Exito(Unit), r)
        coVerify { dao.insertar(match { it.completada }) }
    }

    @Test
    fun `actualizar la preparacion envia cada paso con su marca`() = runTest {
        val cuerpo = slot<AgendaActualizarDto>()
        coEvery { apiOperaciones.actualizarAgenda(5, capture(cuerpo)) } returns dto()

        repo.actualizarPreparacion(5, listOf(ItemChecklist("Barreras", true), ItemChecklist("Boletas")))

        assertEquals(
            listOf(ItemChecklistDto("Barreras", true), ItemChecklistDto("Boletas", false)),
            cuerpo.captured.checklist
        )
    }

    @Test
    fun `eliminar borra de la cache solo si el servicio lo acepto`() = runTest {
        coEvery { apiOperaciones.eliminarAgenda(5) } returns Unit

        repo.eliminarAgenda(5)

        coVerify { dao.borrarPorId(5) }
    }

    @Test
    fun `si eliminar falla la entrada sigue en la cache`() = runTest {
        coEvery { apiOperaciones.eliminarAgenda(5) } throws IOException("sin red")

        val r = repo.eliminarAgenda(5)

        assertTrue(r is Resultado.Fallo)
        coVerify(exactly = 0) { dao.borrarPorId(any()) }
    }

    /* --------------------- Asignación, escalamiento, intervención --------------------- */

    @Test
    fun `asignar y escalar llaman a sus endpoints`() = runTest {
        val asignacion = slot<AsignacionDto>()
        val escalamiento = slot<EscalamientoDto>()
        coEvery { apiIncidencias.asignarTicket("SAU-1", capture(asignacion)) } throws IOException("x")
        coEvery { apiIncidencias.escalarTicket("SAU-1", capture(escalamiento)) } throws IOException("x")

        repo.asignarTicket("SAU-1", "Proveedor externo", "Marcela")
        repo.escalarTicket("SAU-1", "Marcela", "  SLA por vencer ")

        assertEquals(AsignacionDto("Proveedor externo", "Marcela"), asignacion.captured)
        assertEquals(EscalamientoDto("Marcela", "SLA por vencer"), escalamiento.captured)
    }

    @Test
    fun `la intervencion detallada omite los textos vacios`() = runTest {
        val cuerpo = slot<IntervencionDto>()
        coEvery { apiIncidencias.registrarIntervencionDetallada("SAU-1", capture(cuerpo)) } throws IOException("x")

        repo.registrarIntervencionDetallada("SAU-1", "TechPark", "  ", " Ajuste de cámara ", true)

        assertEquals(IntervencionDto("TechPark", null, "Ajuste de cámara", true), cuerpo.captured)
    }
}
