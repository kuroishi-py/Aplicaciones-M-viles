package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.local.AjustesStore
import cl.duoc.sabaterreno.data.remote.DescubridorServicios
import cl.duoc.sabaterreno.data.remote.DireccionServidor
import cl.duoc.sabaterreno.data.remote.OrigenDireccion
import cl.duoc.sabaterreno.ui.pantallas.ServidorUiState
import cl.duoc.sabaterreno.ui.pantallas.ServidorViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * A qué servidor apunta la app y cómo se decide.
 *
 * Lo que se prueba aquí es la coreografía, que es donde está el riesgo: que no
 * se salga a buscar sin permiso —sería perder segundos para no encontrar
 * nada—, que una dirección escrita a mano no la pise el descubrimiento, y que
 * no encontrar servidor deje la app funcionando en vez de romperla.
 *
 * [DireccionServidor] es un objeto con estado global, así que cada prueba lo
 * devuelve a su sitio al terminar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ServidorViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val ajustes: AjustesStore = mockk(relaxed = true)
    private val descubridor: DescubridorServicios = mockk()

    @After
    fun limpiar() {
        DireccionServidor.volverAlPorDefecto()
    }

    private fun conHostGuardado(host: String?) {
        coEvery { ajustes.hostManual } returns flowOf(host)
    }

    private fun seEncuentra(host: String?) {
        coEvery { descubridor.buscar(any()) } returns host
    }

    private fun crear() = ServidorViewModel(ajustes, descubridor)

    /* ------------------- Sin permiso no se busca ------------------- */

    @Test
    fun `sin permiso de red local no se sale a buscar`() = runTest {
        conHostGuardado(null)
        val vm = crear()

        vm.alSaberDelPermiso(concedido = false)
        advanceUntilIdle()

        // Buscar sin permiso es tiempo tirado: ninguna petición llegaría.
        coVerify(exactly = 0) { descubridor.buscar(any()) }
        assertTrue("debe avisarse que falta", vm.estado.value.faltaPermisoRed)
        assertEquals(OrigenDireccion.POR_DEFECTO, vm.estado.value.origen)
    }

    @Test
    fun `sin permiso el boton de buscar explica por que y no busca`() = runTest {
        conHostGuardado(null)
        val vm = crear()
        vm.alSaberDelPermiso(concedido = false)
        advanceUntilIdle()

        vm.buscarEnLaRed()
        advanceUntilIdle()

        coVerify(exactly = 0) { descubridor.buscar(any()) }
        assertNotNull("tiene que decir qué pasa", vm.estado.value.error)
        assertFalse(vm.estado.value.buscando)
    }

    @Test
    fun `una direccion guardada se aplica aunque falte el permiso`() = runTest {
        // Leerla no necesita red; y si luego el permiso aparece, ya está puesta.
        conHostGuardado("10.0.0.7")
        val vm = crear()

        vm.alSaberDelPermiso(concedido = false)
        advanceUntilIdle()

        assertEquals("10.0.0.7", vm.estado.value.host)
        assertEquals(OrigenDireccion.MANUAL, vm.estado.value.origen)
        coVerify(exactly = 0) { descubridor.buscar(any()) }
    }

    /* --------------------- Con permiso se busca -------------------- */

    @Test
    fun `con permiso y sin direccion guardada se busca y se aplica`() = runTest {
        conHostGuardado(null)
        seEncuentra("192.168.1.25")
        val vm = crear()

        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        assertEquals("192.168.1.25", vm.estado.value.host)
        assertEquals(OrigenDireccion.DESCUBIERTA, vm.estado.value.origen)
        assertEquals("192.168.1.25", DireccionServidor.host)
        assertFalse(vm.estado.value.faltaPermisoRed)
    }

    @Test
    fun `lo escrito a mano gana al descubrimiento`() = runTest {
        conHostGuardado("10.0.0.7")
        seEncuentra("192.168.1.25")
        val vm = crear()

        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        assertEquals("10.0.0.7", vm.estado.value.host)
        // Ni siquiera se busca: para qué, si ya hay una elegida a mano.
        coVerify(exactly = 0) { descubridor.buscar(any()) }
    }

    @Test
    fun `no encontrar nada deja la app en la direccion por defecto`() = runTest {
        conHostGuardado(null)
        seEncuentra(null)
        val vm = crear()

        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        assertEquals(DireccionServidor.porDefecto, vm.estado.value.host)
        assertEquals(OrigenDireccion.POR_DEFECTO, vm.estado.value.origen)
        assertFalse("no debe quedarse girando", vm.estado.value.buscando)
    }

    @Test
    fun `mientras busca lo dice`() = runTest {
        conHostGuardado(null)
        coEvery { descubridor.buscar(any()) } coAnswers {
            delay(1_000)
            "192.168.1.25"
        }
        val vm = crear()

        vm.alSaberDelPermiso(concedido = true)
        advanceTimeBy(500)

        assertTrue(vm.estado.value.buscando)

        advanceUntilIdle()
        assertFalse(vm.estado.value.buscando)
    }

    @Test
    fun `avisar dos veces del permiso no vuelve a buscar`() = runTest {
        // La pantalla puede recomponerse; resolver otra vez sería una ronda de
        // peticiones de más por nada.
        conHostGuardado(null)
        seEncuentra("192.168.1.25")
        val vm = crear()

        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()
        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        coVerify(exactly = 1) { descubridor.buscar(any()) }
    }

    /* ------------------- Buscar a petición nuestra ----------------- */

    @Test
    fun `buscar a mano olvida la direccion guardada antes de aplicar`() = runTest {
        conHostGuardado(null)
        seEncuentra("192.168.1.25")
        val vm = crear()
        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        vm.buscarEnLaRed()
        advanceUntilIdle()

        // Si no se olvidara, al reabrir volvería a mandar la vieja.
        coVerify { ajustes.olvidarHost() }
        assertEquals(OrigenDireccion.DESCUBIERTA, vm.estado.value.origen)
        assertNotNull(vm.estado.value.mensaje)
    }

    @Test
    fun `buscar a mano y no encontrar nada sugiere escribirla`() = runTest {
        conHostGuardado(null)
        seEncuentra(null)
        val vm = crear()
        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()

        vm.buscarEnLaRed()
        advanceUntilIdle()

        val error = vm.estado.value.error
        assertNotNull(error)
        assertTrue("debe ofrecer la salida", error!!.contains("mano"))
        assertFalse(vm.estado.value.buscando)
    }

    /* ------------------------ El borrador -------------------------- */

    @Test
    fun `escribir en el campo borra el aviso anterior`() = runTest {
        conHostGuardado(null)
        seEncuentra(null)
        val vm = crear()
        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()
        vm.buscarEnLaRed()
        advanceUntilIdle()
        assertNotNull(vm.estado.value.error)

        vm.cambiarBorrador("192.168.1.9")

        assertNull(vm.estado.value.error)
        assertEquals("192.168.1.9", vm.estado.value.borrador)
    }

    @Test
    fun `una direccion mal escrita no se intenta siquiera`() = runTest {
        conHostGuardado(null)
        val vm = crear()
        vm.alSaberDelPermiso(concedido = false)
        advanceUntilIdle()

        vm.cambiarBorrador("http://192.168.1.9:8001")
        vm.probarYGuardar()
        advanceUntilIdle()

        assertNotNull(vm.estado.value.error)
        coVerify(exactly = 0) { ajustes.guardarHost(any()) }
    }

    @Test
    fun `el aviso se puede cerrar`() = runTest {
        conHostGuardado(null)
        seEncuentra(null)
        val vm = crear()
        vm.alSaberDelPermiso(concedido = true)
        advanceUntilIdle()
        vm.buscarEnLaRed()
        advanceUntilIdle()

        vm.avisoMostrado()

        assertNull(vm.estado.value.error)
        assertNull(vm.estado.value.mensaje)
    }

    /* ----------------------- Estado de la UI ----------------------- */

    @Test
    fun `solo se puede probar una direccion con forma valida`() {
        assertFalse("vacía", ServidorUiState(borrador = "").puedeProbar)
        assertFalse("con puerto", ServidorUiState(borrador = "192.168.1.9:8001").puedeProbar)
        assertTrue("una IP", ServidorUiState(borrador = "192.168.1.9").puedeProbar)
    }

    @Test
    fun `no se puede probar mientras hay algo en curso`() {
        val valida = ServidorUiState(borrador = "192.168.1.9")

        assertFalse(valida.copy(probando = true).puedeProbar)
        assertFalse(valida.copy(buscando = true).puedeProbar)
    }

    @Test
    fun `cada origen se explica de una forma distinta`() {
        val explicaciones = OrigenDireccion.entries.map {
            ServidorUiState(origen = it).explicacionOrigen
        }

        assertEquals("ninguna explicación debe repetirse", 3, explicaciones.toSet().size)
        assertTrue(explicaciones.none { it.isBlank() })
    }
}
