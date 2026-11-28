package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Mantencion
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.rules.SemanaOperacional
import cl.duoc.sabaterreno.ui.pantallas.MantencionViewModel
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

/**
 * Pauta de mantención semanal.
 *
 * Dos reglas de negocio se cruzan aquí: la pauta sólo se registra **firmada
 * con biometría** y **una vez por semana**. Además la lista de ítems la define
 * operaciones en el microservicio, así que el ViewModel la pide y no la asume.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MantencionViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private lateinit var repo: SabaRepository
    private lateinit var historial: MutableStateFlow<List<Mantencion>>

    private val semanaActual = SemanaOperacional.actual()

    @Before
    fun preparar() {
        historial = MutableStateFlow(emptyList())
        repo = mockk {
            every { mantenciones("plaza-italia") } returns historial
        }
        coEvery { repo.catalogoPauta() } returns Catalogo.itemsPauta
        coEvery { repo.sincronizarMantenciones(any()) } returns Resultado.Exito(0)
    }

    private fun crearVm(puedeRegistrar: Boolean = true) =
        MantencionViewModel(repo, "plaza-italia", puedeRegistrar)

    /** Responde conforme a todos los ítems de la pauta. */
    private fun responderTodo(vm: MantencionViewModel) {
        vm.estado.value.items.forEach { vm.responder(it.id, RespuestaPauta.CONFORME) }
    }

    @Test
    fun `al abrir se pide la pauta al microservicio y se sincroniza el historial`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(Catalogo.itemsPauta, vm.estado.value.items)
        coVerify(exactly = 1) { repo.catalogoPauta() }
        coVerify(exactly = 1) { repo.sincronizarMantenciones("plaza-italia") }
    }

    @Test
    fun `el historial que llega por la cache queda en el estado`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        historial.value = listOf(
            Mantencion(
                id = 1,
                parkingId = "plaza-italia",
                semana = "2026-W40",
                etiquetaSemana = "Semana 40",
                autor = "Camila Rojas",
                instante = 0L,
                respuestas = mapOf("lpr" to RespuestaPauta.CONFORME),
                observacion = ""
            )
        )
        advanceUntilIdle()

        assertEquals(1, vm.estado.value.historial.size)
        assertEquals(1, vm.estado.value.anteriores.size)
        assertNull(vm.estado.value.cumplidaEstaSemana)
    }

    @Test
    fun `una pauta de esta semana se reconoce como cumplida`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        historial.value = listOf(
            Mantencion(
                id = 1,
                parkingId = "plaza-italia",
                semana = semanaActual.clave,
                etiquetaSemana = semanaActual.etiqueta,
                autor = "Camila Rojas",
                instante = 0L,
                respuestas = mapOf("lpr" to RespuestaPauta.CONFORME),
                observacion = ""
            )
        )
        advanceUntilIdle()

        assertNotNull(vm.estado.value.cumplidaEstaSemana)
        assertTrue(vm.estado.value.anteriores.isEmpty())
    }

    @Test
    fun `una pauta incompleta no se puede guardar`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.responder("lpr", RespuestaPauta.CONFORME)
        vm.firmaConfirmada()

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        assertTrue(vm.estado.value.mostrarErrores)
        coVerify(exactly = 0) {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `una pauta completa pero sin firma no se guarda`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        responderTodo(vm)

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        assertFalse(vm.estado.value.validacion.valido)
        coVerify(exactly = 0) {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `solo la confirmacion biometrica marca la pauta como firmada`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.firmaRechazada("No se reconoció la huella.")
        assertFalse(vm.estado.value.firmada)
        assertEquals("No se reconoció la huella.", vm.estado.value.avisoFirma)

        vm.firmaConfirmada()
        assertTrue(vm.estado.value.firmada)
        assertNull(vm.estado.value.avisoFirma)
    }

    @Test
    fun `una pauta completa y firmada se manda al microservicio`() = runTest {
        coEvery {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        responderTodo(vm)
        vm.cambiarObservacion("  Todo en orden.  ")
        vm.firmaConfirmada()

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        coVerify {
            repo.guardarMantencion(
                parkingId = "plaza-italia",
                semana = semanaActual.clave,
                etiquetaSemana = semanaActual.etiqueta,
                autor = "Camila Rojas",
                respuestas = any(),
                observacion = "Todo en orden.",
                fotoUri = null,
                firmadaConBiometria = true
            )
        }
    }

    @Test
    fun `al guardar bien se limpia el borrador y el historial llega por la cache`() = runTest {
        coEvery {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        responderTodo(vm)
        vm.firmaConfirmada()

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        assertTrue(vm.estado.value.respuestas.isEmpty())
        assertFalse(vm.estado.value.firmada)
        assertEquals("", vm.estado.value.observacion)
        assertNull(vm.estado.value.error)
    }

    @Test
    fun `si el microservicio no recibe la pauta el borrador no se pierde`() = runTest {
        coEvery {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()
        responderTodo(vm)
        vm.firmaConfirmada()

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        // Lo peor sería hacer repetir la pauta completa por una falla de red.
        assertEquals(Catalogo.itemsPauta.size, vm.estado.value.respuestas.size)
        assertTrue(vm.estado.value.firmada)
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, vm.estado.value.error)
    }

    @Test
    fun `la pauta de la semana no se registra dos veces`() = runTest {
        coEvery {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito(Unit)
        val vm = crearVm()
        advanceUntilIdle()
        historial.value = listOf(
            Mantencion(
                id = 1,
                parkingId = "plaza-italia",
                semana = semanaActual.clave,
                etiquetaSemana = semanaActual.etiqueta,
                autor = "Camila Rojas",
                instante = 0L,
                respuestas = mapOf("lpr" to RespuestaPauta.CONFORME),
                observacion = ""
            )
        )
        advanceUntilIdle()
        responderTodo(vm)
        vm.firmaConfirmada()

        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        coVerify(exactly = 0) {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `un item observado se refleja en el estado`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.responder("caj", RespuestaPauta.OBSERVADO)

        assertTrue(vm.estado.value.hayObservados)
        assertEquals(1, vm.estado.value.completados)
    }

    @Test
    fun `un perfil que solo consulta no puede registrar`() = runTest {
        val vm = crearVm(puedeRegistrar = false)
        advanceUntilIdle()

        assertFalse(vm.estado.value.puedeRegistrar)
    }

    @Test
    fun `sin servicio, la pauta cae en la copia local y la pantalla sigue usable`() = runTest {
        coEvery { repo.catalogoPauta() } returns Catalogo.itemsPauta
        coEvery { repo.sincronizarMantenciones(any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(Catalogo.itemsPauta.size, vm.estado.value.items.size)
    }

    @Test
    fun `el error se puede descartar`() = runTest {
        coEvery {
            repo.guardarMantencion(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()
        responderTodo(vm)
        vm.firmaConfirmada()
        vm.guardar("Camila Rojas")
        advanceUntilIdle()

        vm.errorMostrado()

        assertNull(vm.estado.value.error)
    }
}
