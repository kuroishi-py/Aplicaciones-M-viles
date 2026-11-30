package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import cl.duoc.sabaterreno.domain.model.ItemChecklist
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.ui.pantallas.AgendaViewModel
import cl.duoc.sabaterreno.ui.pantallas.EventoViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Agenda de mantenciones y eventos, y la preparación previa de un evento. */
@OptIn(ExperimentalCoroutinesApi::class)
class AgendaViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private lateinit var repo: SabaRepository
    private lateinit var cache: MutableStateFlow<List<EntradaAgenda>>

    private fun entrada(id: Long, parking: String, tipo: TipoAgenda = TipoAgenda.MANTENCION) =
        EntradaAgenda(id = id, parkingId = parking, tipo = tipo, titulo = "Tarea $id", inicio = 1_000L * id)

    @Before
    fun preparar() {
        cache = MutableStateFlow(listOf(entrada(1, "plaza-italia"), entrada(2, "apumanque")))
        repo = mockk {
            every { agendaDeRed() } returns cache
        }
        coEvery { repo.sincronizarAgenda() } returns Resultado.Exito(2)
    }

    @Test
    fun `un operador solo ve la agenda de su parking`() = runTest {
        val vm = AgendaViewModel(repo, setOf("plaza-italia"))
        advanceUntilIdle()

        assertEquals(listOf(1L), vm.estado.value.entradas.map { it.id })
    }

    @Test
    fun `supervision sin filtro ve toda la red`() = runTest {
        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        assertEquals(2, vm.estado.value.entradas.size)
    }

    @Test
    fun `al abrir pide la agenda al servicio y termina sin error`() = runTest {
        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.sincronizarAgenda() }
        assertFalse(vm.estado.value.sincronizando)
        assertNull(vm.estado.value.error)
    }

    @Test
    fun `si el servicio no responde se informa y se conserva la copia local`() = runTest {
        coEvery { repo.sincronizarAgenda() } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        assertNotNull(vm.estado.value.error)
        assertEquals(2, vm.estado.value.entradas.size)
    }

    @Test
    fun `una entrada nueva en la cache aparece sin recargar`() = runTest {
        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        cache.value = cache.value + entrada(3, "plaza-italia")
        advanceUntilIdle()

        assertEquals(3, vm.estado.value.entradas.size)
    }

    @Test
    fun `se puede elegir otro dia de la semana`() = runTest {
        val vm = AgendaViewModel(repo, null)
        val otro = LocalDate.of(2026, 12, 1)

        vm.elegirDia(otro)

        assertEquals(otro, vm.estado.value.diaElegido)
    }

    @Test
    fun `completar y quitar van al servicio`() = runTest {
        coEvery { repo.completarAgenda(any(), any()) } returns Resultado.Exito(Unit)
        coEvery { repo.eliminarAgenda(any()) } returns Resultado.Exito(Unit)
        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        vm.completar(1, true)
        vm.quitar(2)
        advanceUntilIdle()

        coVerify { repo.completarAgenda(1, true) }
        coVerify { repo.eliminarAgenda(2) }
    }

    @Test
    fun `un fallo al completar se muestra y se puede descartar`() = runTest {
        coEvery { repo.completarAgenda(any(), any()) } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = AgendaViewModel(repo, null)
        advanceUntilIdle()

        vm.completar(1, true)
        advanceUntilIdle()
        assertNotNull(vm.estado.value.error)

        vm.errorMostrado()
        assertNull(vm.estado.value.error)
    }

    /* ----------------------- Preparación de un evento ---------------------- */

    private val evento = EntradaAgenda(
        id = 9, parkingId = "plaza-italia", tipo = TipoAgenda.EVENTO, titulo = "Partido", inicio = 1L,
        checklist = listOf(ItemChecklist("Barreras"), ItemChecklist("Boletas"))
    )

    private fun vmEvento(entrada: EntradaAgenda = evento): EventoViewModel {
        every { repo.entradaAgenda(9) } returns MutableStateFlow(entrada)
        coEvery { repo.actualizarPreparacion(any(), any()) } returns Resultado.Exito(Unit)
        coEvery { repo.completarAgenda(any(), any()) } returns Resultado.Exito(Unit)
        return EventoViewModel(repo, 9)
    }

    @Test
    fun `el evento se carga desde la cache`() = runTest {
        val vm = vmEvento()
        advanceUntilIdle()

        assertFalse(vm.estado.value.cargando)
        assertEquals("Partido", vm.estado.value.entrada?.titulo)
    }

    @Test
    fun `tildar un paso lo envia al servicio con ese paso marcado`() = runTest {
        val vm = vmEvento()
        advanceUntilIdle()

        vm.alternar(0)
        advanceUntilIdle()

        coVerify {
            repo.actualizarPreparacion(
                9,
                listOf(ItemChecklist("Barreras", true), ItemChecklist("Boletas", false))
            )
        }
    }

    @Test
    fun `un indice que no existe se ignora`() = runTest {
        val vm = vmEvento()
        advanceUntilIdle()

        vm.alternar(7)
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.actualizarPreparacion(any(), any()) }
    }

    @Test
    fun `no se puede marcar preparado con pasos pendientes`() = runTest {
        val vm = vmEvento()
        advanceUntilIdle()

        vm.marcarPreparado()
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.completarAgenda(any(), any()) }
    }

    @Test
    fun `con todo tildado se marca preparado`() = runTest {
        val listo = evento.copy(checklist = evento.checklist.map { it.copy(hecho = true) })
        val vm = vmEvento(listo)
        advanceUntilIdle()

        vm.marcarPreparado()
        advanceUntilIdle()

        coVerify { repo.completarAgenda(9, true) }
        assertTrue(vm.estado.value.entrada?.preparado == true)
    }

    @Test
    fun `un evento ya completado no admite mas cambios`() = runTest {
        val cerrado = evento.copy(completada = true)
        val vm = vmEvento(cerrado)
        advanceUntilIdle()

        vm.alternar(0)
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.actualizarPreparacion(any(), any()) }
    }

    @Test
    fun `un fallo al tildar se informa`() = runTest {
        val vm = vmEvento()
        coEvery { repo.actualizarPreparacion(any(), any()) } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        advanceUntilIdle()

        vm.alternar(0)
        advanceUntilIdle()

        assertNotNull(vm.estado.value.error)
        assertFalse(vm.estado.value.trabajando)
    }
}
