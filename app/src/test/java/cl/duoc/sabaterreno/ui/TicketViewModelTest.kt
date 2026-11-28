package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.EventoTicket
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.ui.pantallas.TicketViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Detalle de una incidencia: intervención, notas, cierre y eliminación.
 *
 * Lo central aquí es que el ViewModel **no toca el ticket a mano**: cada
 * operación va al microservicio y el estado nuevo llega por el Flow de la
 * caché, que el repositorio refresca con lo que respondió el servicio. Las
 * pruebas usan un `MutableStateFlow` como caché simulada para comprobar
 * justamente eso.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TicketViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private lateinit var repo: SabaRepository
    private lateinit var cache: MutableStateFlow<Ticket?>

    private val ticketBase = Ticket(
        id = "SAU-2026-0412",
        parkingId = "plaza-italia",
        equipoId = "cajero2",
        falla = "Atasco de billetes / Sin vuelto",
        severidad = Severidad.DEGRADADO,
        estado = EstadoTicket.ESCALADO,
        autor = "Camila Rojas",
        observacion = "Pantalla congelada.",
        creado = 1_795_876_200_000L,
        eventos = listOf(
            EventoTicket(1, "SAU-2026-0412", 1_795_876_200_000L, "Camila Rojas", "Ticket creado.")
        )
    )

    @Before
    fun preparar() {
        cache = MutableStateFlow(ticketBase)
        repo = mockk {
            every { ticketConHistorial("SAU-2026-0412") } returns cache
        }
        coEvery { repo.sincronizarTicket(any()) } returns Resultado.Exito(Unit)
    }

    private fun crearVm() = TicketViewModel(repo, "SAU-2026-0412")

    @Test
    fun `al abrir el detalle se muestra la cache y se pide al servicio la version al dia`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertFalse(vm.estado.value.cargando)
        assertEquals("SAU-2026-0412", vm.estado.value.ticket?.id)
        // Otra persona puede haber movido la incidencia desde el SAU.
        coVerify(exactly = 1) { repo.sincronizarTicket("SAU-2026-0412") }
    }

    @Test
    fun `un ticket que ya no existe deja el estado sin ticket`() = runTest {
        every { repo.ticketConHistorial("SAU-2026-0412") } returns flowOf(null)

        val vm = crearVm()
        advanceUntilIdle()

        assertNull(vm.estado.value.ticket)
        assertFalse(vm.estado.value.cargando)
    }

    /* ------------------------- Intervención ------------------------------- */

    @Test
    fun `registrar la intervencion llama al servicio y avisa al terminar`() = runTest {
        coEvery { repo.registrarIntervencion(any(), any()) } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()

        vm.registrarIntervencion("Diego Fuentes")
        advanceUntilIdle()

        coVerify { repo.registrarIntervencion("SAU-2026-0412", "Diego Fuentes") }
        assertEquals("Intervención registrada.", vm.estado.value.aviso)
        assertNull(vm.estado.value.error)
    }

    @Test
    fun `el estado del ticket no se cambia a mano, llega por la cache`() = runTest {
        coEvery { repo.registrarIntervencion(any(), any()) } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()

        vm.registrarIntervencion("Diego Fuentes")
        advanceUntilIdle()

        // El repositorio aún no refrescó la caché simulada: el ViewModel no se
        // adelanta a inventar el estado nuevo.
        assertEquals(EstadoTicket.ESCALADO, vm.estado.value.ticket?.estado)

        // Cuando la caché se refresca, la pantalla se actualiza sola.
        cache.value = ticketBase.copy(estado = EstadoTicket.EN_INTERVENCION)
        advanceUntilIdle()
        assertEquals(EstadoTicket.EN_INTERVENCION, vm.estado.value.ticket?.estado)
    }

    @Test
    fun `si el servicio esta caido la intervencion informa el error y no avisa exito`() = runTest {
        coEvery { repo.registrarIntervencion(any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()

        vm.registrarIntervencion("Diego Fuentes")
        advanceUntilIdle()

        assertNull(vm.estado.value.aviso)
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, vm.estado.value.error)
        assertFalse(vm.estado.value.trabajando)
    }

    @Test
    fun `intervenir un ticket ya cerrado muestra el conflicto que reporta el servicio`() = runTest {
        coEvery { repo.registrarIntervencion(any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.CONFLICTO, "HTTP 409: ya está cerrada")
        val vm = crearVm()
        advanceUntilIdle()

        vm.registrarIntervencion("Diego Fuentes")
        advanceUntilIdle()

        assertEquals("HTTP 409: ya está cerrada", vm.estado.value.error)
    }

    /* ------------------------------ Cierre -------------------------------- */

    @Test
    fun `una resolucion demasiado corta no llega al servicio`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.abrirCierre()
        vm.cambiarResolucion("listo")

        vm.confirmarCierre("Diego Fuentes")
        advanceUntilIdle()

        assertTrue(vm.estado.value.mostrarErrores)
        coVerify(exactly = 0) { repo.cerrarTicket(any(), any(), any()) }
    }

    @Test
    fun `un cierre valido manda la resolucion sin espacios sobrantes`() = runTest {
        coEvery { repo.cerrarTicket(any(), any(), any()) } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        vm.abrirCierre()
        vm.cambiarResolucion("  Se liberó el atasco y se probó con tres billetes.  ")

        vm.confirmarCierre("Diego Fuentes")
        advanceUntilIdle()

        coVerify {
            repo.cerrarTicket(
                "SAU-2026-0412",
                "Se liberó el atasco y se probó con tres billetes.",
                "Diego Fuentes"
            )
        }
        assertEquals("Incidencia cerrada.", vm.estado.value.aviso)
        assertFalse(vm.estado.value.cerrando)
    }

    @Test
    fun `si el cierre falla la caja de cierre sigue abierta con el texto escrito`() = runTest {
        coEvery { repo.cerrarTicket(any(), any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()
        vm.abrirCierre()
        vm.cambiarResolucion("Se liberó el atasco y se probó con tres billetes.")

        vm.confirmarCierre("Diego Fuentes")
        advanceUntilIdle()

        assertTrue(vm.estado.value.cerrando)
        assertTrue(vm.estado.value.resolucion.isNotBlank())
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, vm.estado.value.error)
    }

    @Test
    fun `cancelar el cierre limpia el borrador`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.abrirCierre()
        vm.cambiarResolucion("algo")

        vm.cancelarCierre()

        assertFalse(vm.estado.value.cerrando)
        assertEquals("", vm.estado.value.resolucion)
    }

    /* ------------------------------- Notas -------------------------------- */

    @Test
    fun `una nota vacia no llega al servicio`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.mostrarCampoNota()
        vm.cambiarNota("   ")

        vm.guardarNota("Camila Rojas")
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.agregarNota(any(), any(), any()) }
    }

    @Test
    fun `una nota valida se envia y cierra el campo`() = runTest {
        coEvery { repo.agregarNota(any(), any(), any()) } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        vm.mostrarCampoNota()
        vm.cambiarNota("Se avisó al jefe de turno")

        vm.guardarNota("Camila Rojas")
        advanceUntilIdle()

        coVerify { repo.agregarNota("SAU-2026-0412", "Se avisó al jefe de turno", "Camila Rojas") }
        assertFalse(vm.estado.value.escribiendoNota)
        assertEquals("Nota agregada.", vm.estado.value.aviso)
    }

    @Test
    fun `si la nota no llega al servicio el campo queda abierto para reintentar`() = runTest {
        coEvery { repo.agregarNota(any(), any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()
        vm.mostrarCampoNota()
        vm.cambiarNota("Se avisó al jefe de turno")

        vm.guardarNota("Camila Rojas")
        advanceUntilIdle()

        assertTrue(vm.estado.value.escribiendoNota)
        assertEquals("Se avisó al jefe de turno", vm.estado.value.nota)
    }

    /* ---------------------------- Eliminación ----------------------------- */

    @Test
    fun `eliminar pide confirmacion antes de llamar al servicio`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.pedirBorrado()

        assertTrue(vm.estado.value.confirmandoBorrado)
        coVerify(exactly = 0) { repo.eliminarTicket(any()) }
    }

    @Test
    fun `cancelar la confirmacion no elimina nada`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.pedirBorrado()

        vm.cancelarBorrado()
        advanceUntilIdle()

        assertFalse(vm.estado.value.confirmandoBorrado)
        coVerify(exactly = 0) { repo.eliminarTicket(any()) }
    }

    @Test
    fun `confirmar el borrado elimina en el servicio y marca la pantalla como terminada`() = runTest {
        coEvery { repo.eliminarTicket("SAU-2026-0412") } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        vm.pedirBorrado()

        vm.confirmarBorrado()
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.eliminarTicket("SAU-2026-0412") }
        assertTrue(vm.estado.value.eliminado)
        assertFalse(vm.estado.value.confirmandoBorrado)
    }

    @Test
    fun `si el servicio no acepta el borrado la pantalla no se cierra`() = runTest {
        coEvery { repo.eliminarTicket(any()) } returns
            Resultado.Fallo(Resultado.Motivo.NO_ENCONTRADO)
        val vm = crearVm()
        advanceUntilIdle()
        vm.pedirBorrado()

        vm.confirmarBorrado()
        advanceUntilIdle()

        assertFalse(vm.estado.value.eliminado)
        assertEquals(Resultado.Motivo.NO_ENCONTRADO.mensaje, vm.estado.value.error)
    }

    /* ------------------------------ Avisos -------------------------------- */

    @Test
    fun `los avisos y errores se pueden descartar`() = runTest {
        coEvery { repo.registrarIntervencion(any(), any()) } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        vm.registrarIntervencion("Diego Fuentes")
        advanceUntilIdle()

        vm.avisoMostrado()
        vm.errorMostrado()

        assertNull(vm.estado.value.aviso)
        assertNull(vm.estado.value.error)
    }
}
