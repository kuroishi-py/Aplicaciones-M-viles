package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.ui.pantallas.AlertasViewModel
import cl.duoc.sabaterreno.ui.pantallas.ProgramarViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalTime

/** Formulario de programación (supervisión) y acciones sobre alertas. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProgramarYAlertasViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val parking = Parking("plaza-italia", "Parking Plaza Italia", "Providencia", -33.43, -70.63)

    private fun repoOk(): SabaRepository = mockk {
        coEvery { sincronizarTickets() } returns Resultado.Exito(0)
        coEvery {
            programar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito(1L)
    }

    /* ------------------------------ Programar ------------------------------ */

    @Test
    fun `con un solo parking queda elegido de entrada`() {
        val vm = ProgramarViewModel(repoOk(), listOf(parking))

        assertEquals("plaza-italia", vm.estado.value.parkingId)
    }

    @Test
    fun `con varios parkings hay que elegir uno`() {
        val otro = parking.copy(id = "apumanque", nombre = "Parking Apumanque")
        val vm = ProgramarViewModel(repoOk(), listOf(parking, otro))

        assertNull(vm.estado.value.parkingId)
    }

    @Test
    fun `el parking inicial tiene prioridad`() {
        val otro = parking.copy(id = "apumanque")
        val vm = ProgramarViewModel(repoOk(), listOf(parking, otro), parkingInicial = "apumanque")

        assertEquals("apumanque", vm.estado.value.parkingId)
    }

    @Test
    fun `sin titulo no se programa y se muestran los errores`() = runTest {
        val repo = repoOk()
        val vm = ProgramarViewModel(repo, listOf(parking))

        vm.programar("Marcela")
        advanceUntilIdle()

        assertNotNull(vm.estado.value.errorTitulo)
        assertFalse(vm.estado.value.programado)
        coVerify(exactly = 0) {
            repo.programar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `sin parking elegido no se programa`() = runTest {
        val repo = repoOk()
        val vm = ProgramarViewModel(repo, listOf(parking, parking.copy(id = "otro")))
        vm.cambiar { copy(titulo = "Limpieza LPR") }

        vm.programar("Marcela")
        advanceUntilIdle()

        assertNotNull(vm.estado.value.errorParking)
        assertFalse(vm.estado.value.programado)
    }

    @Test
    fun `un formulario valido se envia y queda programado`() = runTest {
        val repo = repoOk()
        val vm = ProgramarViewModel(repo, listOf(parking))
        vm.cambiar { copy(titulo = "Limpieza LPR", repeticion = Repeticion.SEMANAL) }

        vm.programar("Marcela")
        advanceUntilIdle()

        assertTrue(vm.estado.value.programado)
        coVerify {
            repo.programar(
                "plaza-italia", TipoAgenda.MANTENCION, "Limpieza LPR", any(), any(), any(),
                any(), Repeticion.SEMANAL, "", emptyList(), "Marcela"
            )
        }
    }

    @Test
    fun `en un evento la preparacion se separa por lineas y se descartan las vacias`() = runTest {
        val repo = repoOk()
        val vm = ProgramarViewModel(repo, listOf(parking))
        vm.cambiar {
            copy(
                tipo = TipoAgenda.EVENTO, titulo = "Partido", impacto = "Alta afluencia",
                preparacion = "Revisar barreras\n\n  Reponer boletas  \n"
            )
        }

        vm.programar("Marcela")
        advanceUntilIdle()

        coVerify {
            repo.programar(
                any(), TipoAgenda.EVENTO, any(), any(), any(), any(), any(), any(),
                "Alta afluencia", listOf("Revisar barreras", "Reponer boletas"), any()
            )
        }
    }

    @Test
    fun `en una mantencion no se envia preparacion ni impacto aunque se hayan escrito`() = runTest {
        val repo = repoOk()
        val vm = ProgramarViewModel(repo, listOf(parking))
        vm.cambiar { copy(titulo = "Limpieza LPR", impacto = "x", preparacion = "algo") }

        vm.programar("Marcela")
        advanceUntilIdle()

        coVerify {
            repo.programar(any(), TipoAgenda.MANTENCION, any(), any(), any(), any(), any(), any(), "", emptyList(), any())
        }
    }

    @Test
    fun `si el servicio rechaza se informa y no se da por programado`() = runTest {
        val repo = repoOk()
        coEvery {
            repo.programar(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = ProgramarViewModel(repo, listOf(parking))
        vm.cambiar { copy(titulo = "Limpieza LPR") }

        vm.programar("Marcela")
        advanceUntilIdle()

        assertFalse(vm.estado.value.programado)
        assertNotNull(vm.estado.value.error)
        assertFalse(vm.estado.value.guardando)
    }

    @Test
    fun `la hora se mueve de a 30 minutos y no se sale del dia`() {
        val vm = ProgramarViewModel(repoOk(), listOf(parking))

        vm.moverHora(30)
        assertEquals(LocalTime.of(11, 0), vm.estado.value.hora)

        repeat(60) { vm.moverHora(30) }
        assertEquals(LocalTime.of(23, 30), vm.estado.value.hora)

        repeat(60) { vm.moverHora(-30) }
        assertEquals(LocalTime.of(0, 0), vm.estado.value.hora)
    }

    /* ------------------------------- Alertas ------------------------------- */

    @Test
    fun `al abrir alertas se refrescan las incidencias`() = runTest {
        val repo = repoOk()
        AlertasViewModel(repo)
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.sincronizarTickets() }
    }

    @Test
    fun `asignar avisa a quien se asigno`() = runTest {
        val repo = repoOk()
        coEvery { repo.asignarTicket(any(), any(), any()) } returns Resultado.Exito(Unit)
        val vm = AlertasViewModel(repo)

        vm.asignar("SAU-2026-0001", "Proveedor externo", "Marcela")
        advanceUntilIdle()

        coVerify { repo.asignarTicket("SAU-2026-0001", "Proveedor externo", "Marcela") }
        assertEquals("Incidencia asignada a Proveedor externo.", vm.estado.value.aviso)
        assertFalse(vm.estado.value.trabajando)
    }

    @Test
    fun `escalar llama al servicio con el motivo`() = runTest {
        val repo = repoOk()
        coEvery { repo.escalarTicket(any(), any(), any()) } returns Resultado.Exito(Unit)
        val vm = AlertasViewModel(repo)

        vm.escalar("SAU-2026-0001", "Marcela", "SLA por vencer")
        advanceUntilIdle()

        coVerify { repo.escalarTicket("SAU-2026-0001", "Marcela", "SLA por vencer") }
        assertEquals("Incidencia escalada.", vm.estado.value.aviso)
    }

    @Test
    fun `un conflicto del servicio se muestra y el mensaje se puede cerrar`() = runTest {
        val repo = repoOk()
        coEvery { repo.escalarTicket(any(), any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.CONFLICTO, "HTTP 409: ya está cerrada")
        val vm = AlertasViewModel(repo)

        vm.escalar("SAU-2026-0001", "Marcela", "")
        advanceUntilIdle()
        assertEquals("HTTP 409: ya está cerrada", vm.estado.value.error)
        assertNull(vm.estado.value.aviso)

        vm.mensajeMostrado()
        assertNull(vm.estado.value.error)
    }
}
